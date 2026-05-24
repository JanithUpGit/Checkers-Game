package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Computer;
import com.janith.checkersgame.Piece;

import java.util.List;

public class NeuralTrainingGame {
    public static class Result {
        public String winner;
        public int moves;
        public double totalReward;
    }

    private static final int MAX_MOVES = 260;
    private static final double DISCOUNT = 0.94;
    private final NeuralNetworkModel model;
    private final LegalMoveProvider moveProvider = new LegalMoveProvider();
    private final HybridNeuralPlayer learner;
    private final RandomMovePlayer randomOpponent;
    private final Computer minimaxOpponent = new Computer();
    private final TerminalBoardView boardView = new TerminalBoardView();
    private final TrainingGame.OpponentType opponentType;
    private final boolean watch;
    private HybridNeuralPlayer.Decision pendingDecision;
    private int beforeComputerScore;
    private int beforePlayerScore;
    private int beforeComputerKings;

    public NeuralTrainingGame(NeuralNetworkModel model, TrainingGame.OpponentType opponentType, boolean watch, int searchDepth) {
        this.model = model;
        this.learner = new HybridNeuralPlayer(model, moveProvider, searchDepth);
        this.randomOpponent = new RandomMovePlayer(moveProvider);
        this.opponentType = opponentType;
        this.watch = watch;
        this.minimaxOpponent.setLogMovements(false);
    }

    public Result play() {
        Bord bord = new Bord("janith", "Computer");
        Result result = new Result();
        result.winner = "draw";
        pendingDecision = null;

        if (watch) {
            System.out.println("\nNew neural hybrid training game. Opponent=" + opponentType);
            boardView.print(bord);
        }

        for (int moveCount = 1; moveCount <= MAX_MOVES; moveCount++) {
            result.moves = moveCount;
            if (playOpponentTurn(bord, result)) {
                break;
            }
            if (playLearnerTurn(bord, result)) {
                break;
            }
        }

        if (result.winner.equals("draw")) {
            trainPendingMove(bord, result, scoreDiffReward(bord), true);
        }
        model.finishGame();
        return result;
    }

    private boolean playLearnerTurn(Bord bord, Result result) {
        HybridNeuralPlayer.Decision decision = learner.chooseMove(bord, bord.player2, bord.player1, true);
        if (decision == null) {
            result.winner = bord.player1;
            result.totalReward -= 1;
            return true;
        }

        beforeComputerScore = bord.getScore(bord.player2);
        beforePlayerScore = bord.getScore(bord.player1);
        beforeComputerKings = countSuperPieces(bord, bord.player2);

        try {
            moveProvider.applyMove(bord, bord.player2, decision.movement);
        } catch (Exception e) {
            model.train(decision.stateFeatures, -1);
            result.totalReward -= 1;
            return false;
        }

        if (watch) {
            System.out.println("Neural hybrid: " + boardView.movementText(decision.movement));
            boardView.print(bord);
        }

        if (bord.getScore(bord.player2) >= 30) {
            model.train(decision.stateFeatures, 1);
            result.totalReward += 1;
            result.winner = bord.player2;
            return true;
        }

        pendingDecision = decision;
        return false;
    }

    private boolean playOpponentTurn(Bord bord, Result result) {
        List<int[]> movement = chooseOpponentMove(bord);
        if (movement == null) {
            result.winner = bord.player2;
            trainPendingMove(bord, result, 1, true);
            return true;
        }

        if (opponentType == TrainingGame.OpponentType.RANDOM) {
            try {
                moveProvider.applyMove(bord, bord.player1, movement);
            } catch (Exception ignored) {
                return false;
            }
        }

        if (watch) {
            System.out.println(opponentType + ": " + boardView.movementText(movement));
            boardView.print(bord);
        }

        if (bord.getScore(bord.player1) >= 30) {
            result.winner = bord.player1;
            trainPendingMove(bord, result, -1, true);
            return true;
        }

        trainPendingMove(bord, result, shapedReward(bord), false);
        return false;
    }

    private List<int[]> chooseOpponentMove(Bord bord) {
        if (opponentType == TrainingGame.OpponentType.MINIMAX) {
            try {
                return minimaxOpponent.play(bord, bord.player1, bord.player2);
            } catch (Exception e) {
                return null;
            }
        }
        return randomOpponent.chooseMove(bord, bord.player1, bord.player2);
    }

    private void trainPendingMove(Bord bord, Result result, double reward, boolean terminal) {
        if (pendingDecision == null) {
            result.totalReward += reward;
            return;
        }
        double future = terminal ? 0 : learner.evaluateFuture(bord, bord.player2, bord.player1);
        double target = clamp(reward + DISCOUNT * future);
        model.train(pendingDecision.stateFeatures, target);
        result.totalReward += reward;
        pendingDecision = null;
    }

    private double shapedReward(Bord bord) {
        double captured = (bord.getScore(bord.player2) - beforeComputerScore) / 8.0;
        double lost = (bord.getScore(bord.player1) - beforePlayerScore) / 8.0;
        double kings = (countSuperPieces(bord, bord.player2) - beforeComputerKings) * 0.25;
        double mobility = (
            moveProvider.getLegalMoves(bord, bord.player2, bord.player1).size()
                - moveProvider.getLegalMoves(bord, bord.player1, bord.player2).size()
        ) / 80.0;
        return clamp(captured - lost + kings + mobility);
    }

    private double scoreDiffReward(Bord bord) {
        return clamp((bord.getScore(bord.player2) - bord.getScore(bord.player1)) / 30.0);
    }

    private int countSuperPieces(Bord bord, String player) {
        int count = 0;
        for (List<Piece> row : bord.arrangedBord) {
            for (Piece piece : row) {
                if (piece.team.equals(player) && piece.superPrivilege) {
                    count++;
                }
            }
        }
        return count;
    }

    private double clamp(double value) {
        return Math.max(-1.0, Math.min(1.0, value));
    }
}
