package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Computer;
import com.janith.checkersgame.Piece;

import java.util.List;

public class TrainingGame {
    public enum OpponentType {
        RANDOM,
        MINIMAX;

        public static OpponentType from(String value) {
            if (value == null) {
                return RANDOM;
            }
            try {
                return OpponentType.valueOf(value.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return RANDOM;
            }
        }
    }

    public static class Result {
        public String winner;
        public int moves;
        public double totalReward;
    }

    private static final int MAX_MOVES = 260;
    private final QLearningModel model;
    private final LegalMoveProvider moveProvider = new LegalMoveProvider();
    private final QLearningPlayer learner;
    private final RandomMovePlayer opponent;
    private final Computer minimaxOpponent = new Computer();
    private final TerminalBoardView boardView = new TerminalBoardView();
    private final OpponentType opponentType;
    private final boolean watch;
    private QLearningPlayer.Decision lastLearnerDecision;

    public TrainingGame(QLearningModel model) {
        this(model, OpponentType.RANDOM, false);
    }

    public TrainingGame(QLearningModel model, OpponentType opponentType, boolean watch) {
        this.model = model;
        this.learner = new QLearningPlayer(model, moveProvider);
        this.opponent = new RandomMovePlayer(moveProvider);
        this.opponentType = opponentType;
        this.watch = watch;
        this.minimaxOpponent.setLogMovements(false);
    }

    public Result play() {
        Bord bord = new Bord("Computer", "janith");
        Result result = new Result();
        result.winner = "draw";
        lastLearnerDecision = null;

        if (watch) {
            System.out.println("\nNew training game. Opponent=" + opponentType);
            boardView.print(bord);
        }

        for (int moveCount = 1; moveCount <= MAX_MOVES; moveCount++) {
            result.moves = moveCount;
            if (playLearnerTurn(bord, result)) {
                break;
            }
            if (playOpponentTurn(bord, result)) {
                break;
            }
        }

        if (result.winner.equals("draw")) {
            rewardTerminalDraw(bord, result);
        }
        model.finishGame();
        return result;
    }

    private boolean playLearnerTurn(Bord bord, Result result) {
        QLearningPlayer.Decision decision = learner.chooseMove(bord, bord.player1, bord.player2, true);
        if (decision == null) {
            result.winner = bord.player2;
            result.totalReward -= 100;
            return true;
        }
        lastLearnerDecision = decision;

        int beforeComputerScore = bord.getScore(bord.player1);
        int beforePlayerScore = bord.getScore(bord.player2);
        int beforeSuperPieces = countSuperPieces(bord, bord.player1);

        try {
            moveProvider.applyMove(bord, bord.player1, decision.movement);
        } catch (Exception e) {
            model.update(decision.state, decision.action, -80, 0);
            result.totalReward -= 80;
            return false;
        }

        if (watch) {
            System.out.println("Learner: " + boardView.movementText(decision.movement));
            boardView.print(bord);
        }

        double reward = immediateReward(bord, beforeComputerScore, beforePlayerScore, beforeSuperPieces);
        if (bord.getScore(bord.player1) >= 30) {
            reward += 100;
            result.winner = bord.player1;
            model.update(decision.state, decision.action, reward, 0);
            result.totalReward += reward;
            return true;
        }

        double futureValue = learner.bestFutureValue(bord, bord.player1, bord.player2);
        model.update(decision.state, decision.action, reward, futureValue);
        result.totalReward += reward;
        return false;
    }

    private boolean playOpponentTurn(Bord bord, Result result) {
        List<int[]> movement = chooseOpponentMove(bord);
        if (movement == null) {
            result.winner = bord.player1;
            result.totalReward += 100;
            return true;
        }

        if (opponentType == OpponentType.RANDOM) {
            try {
                moveProvider.applyMove(bord, bord.player2, movement);
            } catch (Exception ignored) {
                return false;
            }
        }

        if (watch) {
            System.out.println(opponentType + ": " + boardView.movementText(movement));
            boardView.print(bord);
        }

        if (bord.getScore(bord.player2) >= 30) {
            result.winner = bord.player2;
            punishLastLearnerMove(result, -100);
            return true;
        }
        return false;
    }

    private List<int[]> chooseOpponentMove(Bord bord) {
        if (opponentType == OpponentType.MINIMAX) {
            try {
                return minimaxOpponent.play(bord, bord.player2, bord.player1);
            } catch (Exception e) {
                return null;
            }
        }
        return opponent.chooseMove(bord, bord.player2, bord.player1);
    }

    private double immediateReward(Bord bord, int beforeComputerScore, int beforePlayerScore, int beforeSuperPieces) {
        int capturedPieces = bord.getScore(bord.player1) - beforeComputerScore;
        int lostPieces = bord.getScore(bord.player2) - beforePlayerScore;
        int newSuperPieces = countSuperPieces(bord, bord.player1) - beforeSuperPieces;

        double reward = 0;
        reward += capturedPieces * 18;
        reward -= lostPieces * 20;
        reward += newSuperPieces * 30;
        reward += mobilityReward(bord) * 0.25;
        return reward;
    }

    private double mobilityReward(Bord bord) {
        int learnerMoves = moveProvider.getLegalMoves(bord, bord.player1, bord.player2).size();
        int opponentMoves = moveProvider.getLegalMoves(bord, bord.player2, bord.player1).size();
        return learnerMoves - opponentMoves;
    }

    private void rewardTerminalDraw(Bord bord, Result result) {
        int scoreDiff = bord.getScore(bord.player1) - bord.getScore(bord.player2);
        double reward = scoreDiff * 5.0;
        if (lastLearnerDecision != null) {
            model.update(lastLearnerDecision.state, lastLearnerDecision.action, reward, 0);
        }
        result.totalReward += reward;
    }

    private void punishLastLearnerMove(Result result, double reward) {
        if (lastLearnerDecision != null) {
            model.update(lastLearnerDecision.state, lastLearnerDecision.action, reward, 0);
            result.totalReward += reward;
        }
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
}
