package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Computer;
import com.janith.checkersgame.Piece;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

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
    private final QLearningPlayer qTeacher;
    private final boolean hasQTeacher;
    private final BoardFeatures boardFeatures = new BoardFeatures();
    private final RandomMovePlayer randomOpponent;
    private final Computer minimaxOpponent = new Computer();
    private final TerminalBoardView boardView = new TerminalBoardView();
    private final TrainingGame.OpponentType opponentType;
    private final boolean watch;
    private HybridNeuralPlayer.Decision pendingDecision;
    private int beforeComputerScore;
    private int beforePlayerScore;
    private int beforeComputerKings;

    private static class SimulationState {
        String bordJson;
        int[] lastMovementEndPosition;
        int[] lastMovementPiecePosition;
        String lastMovementDid;
        boolean lastMovementIsCapture;
        List<int[]> lastDeletedPieces;
    }

    public NeuralTrainingGame(
        NeuralNetworkModel model,
        QLearningModel qTeacherModel,
        TrainingGame.OpponentType opponentType,
        boolean watch,
        int searchDepth
    ) {
        this.model = model;
        this.learner = new HybridNeuralPlayer(model, moveProvider, searchDepth);
        this.qTeacher = new QLearningPlayer(qTeacherModel, moveProvider);
        this.hasQTeacher = qTeacherModel.getKnownValues() > 0;
        this.randomOpponent = new RandomMovePlayer(moveProvider);
        this.opponentType = opponentType;
        this.watch = watch;
        this.minimaxOpponent.setLogMovements(false);
    }

    public Result play() {
        Bord bord = new Bord("Computer", "janith");
        Result result = new Result();
        result.winner = "draw";
        pendingDecision = null;

        if (watch) {
            System.out.println("\nNew neural hybrid training game. Opponent=" + opponentType);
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
            trainPendingMove(bord, result, scoreDiffReward(bord), true);
        }
        model.finishGame();
        return result;
    }

    private boolean playLearnerTurn(Bord bord, Result result) {
        HybridNeuralPlayer.Decision decision = chooseLearnerMove(bord);
        if (decision == null) {
            result.winner = bord.player2;
            result.totalReward -= 1;
            return true;
        }

        beforeComputerScore = bord.getScore(bord.player1);
        beforePlayerScore = bord.getScore(bord.player2);
        beforeComputerKings = countSuperPieces(bord, bord.player1);

        try {
            moveProvider.applyMove(bord, bord.player1, decision.movement);
        } catch (Exception e) {
            model.train(decision.stateFeatures, -1);
            result.totalReward -= 1;
            return false;
        }

        if (watch) {
            System.out.println("Neural hybrid: " + boardView.movementText(decision.movement));
            boardView.print(bord);
        }

        if (bord.getScore(bord.player1) >= 30) {
            model.train(decision.stateFeatures, 1);
            result.totalReward += 1;
            result.winner = bord.player1;
            return true;
        }

        pendingDecision = decision;
        return false;
    }

    private HybridNeuralPlayer.Decision chooseLearnerMove(Bord bord) {
        if (hasQTeacher) {
            QLearningPlayer.Decision teacherDecision = qTeacher.chooseMove(bord, bord.player1, bord.player2, false);
            if (teacherDecision != null) {
                return new HybridNeuralPlayer.Decision(
                    boardFeatures.encode(bord, bord.player1, bord.player2),
                    teacherDecision.movement
                );
            }
        }
        return learner.chooseMove(bord, bord.player1, bord.player2, true);
    }

    private boolean playOpponentTurn(Bord bord, Result result) {
        List<int[]> movement = chooseOpponentMove(bord);
        if (movement == null) {
            result.winner = bord.player1;
            trainPendingMove(bord, result, 1, true);
            return true;
        }

        if (opponentType == TrainingGame.OpponentType.RANDOM) {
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
            trainPendingMove(bord, result, -1, true);
            return true;
        }

        trainPendingMove(bord, result, shapedReward(bord), false);
        return false;
    }

    private List<int[]> chooseOpponentMove(Bord bord) {
        if (opponentType == TrainingGame.OpponentType.MINIMAX) {
            try {
                return minimaxOpponent.play(bord, bord.player2, bord.player1);
            } catch (Exception e) {
                return null;
            }
        }
        return randomOpponent.chooseMove(bord, bord.player2, bord.player1);
    }

    private void trainPendingMove(Bord bord, Result result, double reward, boolean terminal) {
        if (pendingDecision == null) {
            result.totalReward += reward;
            return;
        }
        double future = terminal ? 0 : bestTeacherAwareFuture(bord);
        double target = clamp(reward + DISCOUNT * future);
        model.train(pendingDecision.stateFeatures, target);
        result.totalReward += reward;
        pendingDecision = null;
    }

    private double bestTeacherAwareFuture(Bord bord) {
        if (hasQTeacher) {
            QLearningPlayer.Decision teacherDecision = qTeacher.chooseMove(bord, bord.player1, bord.player2, false);
            if (teacherDecision != null) {
                SimulationState savedState = saveSimulationState(bord);
                try {
                    moveProvider.applyMove(bord, bord.player1, teacherDecision.movement);
                    return scoreDiffReward(bord);
                } catch (Exception ignored) {
                    return 0;
                } finally {
                    restoreSimulationState(bord, savedState);
                }
            }
        }
        return learner.evaluateFuture(bord, bord.player1, bord.player2);
    }

    private double shapedReward(Bord bord) {
        double captured = (bord.getScore(bord.player1) - beforeComputerScore) / 8.0;
        double lost = (bord.getScore(bord.player2) - beforePlayerScore) / 8.0;
        double kings = (countSuperPieces(bord, bord.player1) - beforeComputerKings) * 0.25;
        double mobility = (
            moveProvider.getLegalMoves(bord, bord.player1, bord.player2).size()
                - moveProvider.getLegalMoves(bord, bord.player2, bord.player1).size()
        ) / 80.0;
        return clamp(captured - lost + kings + mobility);
    }

    private double scoreDiffReward(Bord bord) {
        return clamp((bord.getScore(bord.player1) - bord.getScore(bord.player2)) / 30.0);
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

    private SimulationState saveSimulationState(Bord bord) {
        SimulationState state = new SimulationState();
        state.bordJson = bord.savaBordJson();
        state.lastMovementEndPosition = copyArray(bord.lastMovementEndPosition);
        state.lastMovementPiecePosition = copyArray(bord.lastMovementPiecePosition);
        state.lastMovementDid = bord.lastMovementDid;
        state.lastMovementIsCapture = bord.lastMovementIsCapture;
        state.lastDeletedPieces = copyMovement(bord.lastDeletedPieces);
        return state;
    }

    private void restoreSimulationState(Bord bord, SimulationState state) {
        bord.loadBordFromJson(state.bordJson);
        bord.lastMovementEndPosition = copyArray(state.lastMovementEndPosition);
        bord.lastMovementPiecePosition = copyArray(state.lastMovementPiecePosition);
        bord.lastMovementDid = state.lastMovementDid;
        bord.lastMovementIsCapture = state.lastMovementIsCapture;
        bord.lastDeletedPieces = copyMovement(state.lastDeletedPieces);
    }

    private int[] copyArray(int[] array) {
        return array == null ? null : Arrays.copyOf(array, array.length);
    }

    private List<int[]> copyMovement(List<int[]> movement) {
        return movement == null ? null : movement.stream()
            .map(this::copyArray)
            .collect(Collectors.toList());
    }
}
