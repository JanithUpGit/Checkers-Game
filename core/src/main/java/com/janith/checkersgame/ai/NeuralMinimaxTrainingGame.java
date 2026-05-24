package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Computer;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class NeuralMinimaxTrainingGame {
    public static class Result {
        public String winner;
        public int moves;
        public double totalReward;
    }

    private static final int MAX_MOVES = 260;
    private final NeuralNetworkModel model;
    private final BoardFeatures boardFeatures = new BoardFeatures();
    private final LegalMoveProvider moveProvider = new LegalMoveProvider();
    private final Computer neuralMinimax = new Computer();
    private final Computer plainMinimax = new Computer();
    private final TerminalBoardView boardView = new TerminalBoardView();
    private final boolean watch;
    private final boolean training;
    private double[] pendingFeatures;
    private String neuralPlayer;
    private String plainPlayer;
    private int gamesPlayed;

    private static class SimulationState {
        String bordJson;
        int[] lastMovementEndPosition;
        int[] lastMovementPiecePosition;
        String lastMovementDid;
        boolean lastMovementIsCapture;
        List<int[]> lastDeletedPieces;
    }

    public NeuralMinimaxTrainingGame(NeuralNetworkModel model, boolean watch, int searchDepth) {
        this(model, watch, searchDepth, true);
    }

    public NeuralMinimaxTrainingGame(NeuralNetworkModel model, boolean watch, int searchDepth, boolean training) {
        this.model = model;
        this.watch = watch;
        this.training = training;
        this.neuralMinimax.setLogMovements(false);
        this.plainMinimax.setLogMovements(false);
        this.neuralMinimax.setDifficulty(difficulty(searchDepth));
        this.plainMinimax.setDifficulty(difficulty(searchDepth));
        this.neuralMinimax.setNeuralModel(model);
        this.neuralMinimax.setNeuralEvaluationWeight(neuralWeight(searchDepth));
        this.plainMinimax.setNeuralEvaluationEnabled(false);
    }

    public Result play() {
        boolean neuralFirst = gamesPlayed % 2 == 0;
        Bord bord = neuralFirst ? new Bord("Computer", "janith") : new Bord("janith", "Computer");
        neuralPlayer = "Computer";
        plainPlayer = "janith";
        Result result = new Result();
        result.winner = "draw";
        pendingFeatures = null;

        if (watch) {
            System.out.println("\nNew minimax training game. Computer=minimax+neural, janith=plain minimax");
            boardView.print(bord);
        }

        for (int moveCount = 1; moveCount <= MAX_MOVES; moveCount++) {
            result.moves = moveCount;
            if (neuralFirst) {
                if (playNeuralMinimaxTurn(bord, result)) {
                    break;
                }
                if (playPlainMinimaxTurn(bord, result)) {
                    break;
                }
            } else {
                if (playPlainMinimaxTurn(bord, result)) {
                    break;
                }
                if (playNeuralMinimaxTurn(bord, result)) {
                    break;
                }
            }
        }

        if (result.winner.equals("draw")) {
            trainPendingMove(bord, result, scoreDiffReward(bord), true);
        }
        if (training) {
            model.finishGame();
        }
        gamesPlayed++;
        return result;
    }

    private boolean playNeuralMinimaxTurn(Bord bord, Result result) {
        pendingFeatures = boardFeatures.encode(bord, neuralPlayer, plainPlayer);
        trainEvaluatorFromPlainMinimax(bord, neuralPlayer, plainPlayer);
        trainEvaluatorFromBestAlternative(bord, neuralPlayer, plainPlayer);

        try {
            List<int[]> movement = neuralMinimax.play(bord, neuralPlayer, plainPlayer);
            if (watch) {
                System.out.println("Minimax+neural: " + boardView.movementText(movement));
                boardView.print(bord);
            }
        } catch (Exception e) {
            trainModel(pendingFeatures, -1);
            result.totalReward -= 1;
            result.winner = plainPlayer;
            pendingFeatures = null;
            return true;
        }

        if (bord.getScore(neuralPlayer) >= 30) {
            trainModel(pendingFeatures, 1);
            result.totalReward += 1;
            result.winner = neuralPlayer;
            pendingFeatures = null;
            return true;
        }
        return false;
    }

    private boolean playPlainMinimaxTurn(Bord bord, Result result) {
        try {
            List<int[]> movement = plainMinimax.play(bord, plainPlayer, neuralPlayer);
            if (watch) {
                System.out.println("Plain minimax: " + boardView.movementText(movement));
                boardView.print(bord);
            }
        } catch (Exception e) {
            result.winner = neuralPlayer;
            trainPendingMove(bord, result, 1, true);
            return true;
        }

        if (bord.getScore(plainPlayer) >= 30) {
            result.winner = plainPlayer;
            trainPendingMove(bord, result, scoreDiffReward(bord), true);
            return true;
        }

        trainPendingMove(bord, result, scoreDiffReward(bord), false);
        return false;
    }

    private void trainPendingMove(Bord bord, Result result, double reward, boolean terminal) {
        if (pendingFeatures == null) {
            result.totalReward += reward;
            return;
        }

        double target = terminal ? reward : plainMinimaxTarget(bord, neuralPlayer, plainPlayer);
        trainModel(pendingFeatures, target);
        result.totalReward += reward;
        pendingFeatures = null;
    }

    private void trainModel(double[] features, double target) {
        if (training) {
            model.train(features, target);
            neuralMinimax.clearNeuralEvaluationCache();
        }
    }

    private void trainEvaluatorFromPlainMinimax(Bord bord, String player, String opponent) {
        trainModel(boardFeatures.encode(bord, player, opponent), plainMinimaxTarget(bord, player, opponent));
    }

    private void trainEvaluatorFromBestAlternative(Bord bord, String player, String opponent) {
        List<List<int[]>> legalMoves = moveProvider.getLegalMoves(bord, player, opponent);
        if (legalMoves.size() < 2) {
            return;
        }

        SimulationState savedState = saveSimulationState(bord);
        double baselineTarget = plainMinimaxTarget(bord, player, opponent);
        double bestTarget = baselineTarget;
        for (List<int[]> movement : legalMoves) {
            try {
                moveProvider.applyMove(bord, player, movement);
                double target = compareTargetAfterMove(bord, player, opponent);
                if (target > bestTarget) {
                    bestTarget = target;
                }
            } catch (Exception ignored) {
                // Skip invalid generated moves.
            } finally {
                restoreSimulationState(bord, savedState);
            }
        }

        if (bestTarget > baselineTarget + 0.08) {
            trainModel(boardFeatures.encode(bord, player, opponent), clamp(baselineTarget + 0.05));
        }
    }

    private double compareTargetAfterMove(Bord bord, String player, String opponent) {
        if (bord.getScore(player) >= 30) {
            return 1;
        }
        if (bord.getScore(opponent) >= 30) {
            return -1;
        }

        double baseTarget = plainMinimaxTarget(bord, player, opponent);
        double opponentPressure = bestOpponentReplyTarget(bord, player, opponent);
        return clamp(baseTarget - opponentPressure * 0.65);
    }

    private double bestOpponentReplyTarget(Bord bord, String player, String opponent) {
        List<List<int[]>> replies = moveProvider.getLegalMoves(bord, opponent, player);
        if (replies.isEmpty()) {
            return -1;
        }

        SimulationState savedState = saveSimulationState(bord);
        double bestOpponentTarget = -1;
        for (List<int[]> reply : replies) {
            try {
                moveProvider.applyMove(bord, opponent, reply);
                double target = plainMinimaxTarget(bord, opponent, player);
                if (target > bestOpponentTarget) {
                    bestOpponentTarget = target;
                }
            } catch (Exception ignored) {
                // Skip invalid generated replies.
            } finally {
                restoreSimulationState(bord, savedState);
            }
        }
        return bestOpponentTarget;
    }

    private double plainMinimaxTarget(Bord bord, String player, String opponent) {
        return clamp(plainMinimax.heuristicEvaluation(bord, player, opponent) / 1400.0);
    }

    private double scoreDiffReward(Bord bord) {
        return clamp((bord.getScore(neuralPlayer) - bord.getScore(plainPlayer)) / 30.0);
    }

    private Computer.AiDifficulty difficulty(int depth) {
        if (depth >= 4) {
            return Computer.AiDifficulty.EXPERT;
        }
        if (depth == 3) {
            return Computer.AiDifficulty.HARD;
        }
        if (depth == 2) {
            return Computer.AiDifficulty.NORMAL;
        }
        return Computer.AiDifficulty.EASY;
    }

    private int neuralWeight(int depth) {
        if (depth >= 3) {
            return 1;
        }
        if (depth == 2) {
            return 1;
        }
        return 1;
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
