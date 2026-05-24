package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Computer;
import com.janith.checkersgame.Piece;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

public class HybridNeuralPlayer {
    public static class Decision {
        public final double[] stateFeatures;
        public final List<int[]> movement;

        Decision(double[] stateFeatures, List<int[]> movement) {
            this.stateFeatures = stateFeatures;
            this.movement = movement;
        }
    }

    private static class SimulationState {
        String bordJson;
        int[] lastMovementEndPosition;
        int[] lastMovementPiecePosition;
        String lastMovementDid;
        boolean lastMovementIsCapture;
        List<int[]> lastDeletedPieces;
    }

    private final NeuralNetworkModel model;
    private final LegalMoveProvider moveProvider;
    private final BoardFeatures boardFeatures = new BoardFeatures();
    private final Computer teacher = new Computer();
    private final Random random = new Random();
    private final int searchDepth;

    public HybridNeuralPlayer(NeuralNetworkModel model, LegalMoveProvider moveProvider, int searchDepth) {
        this.model = model;
        this.moveProvider = moveProvider;
        this.searchDepth = Math.max(1, searchDepth);
        this.teacher.setLogMovements(false);
        this.teacher.setDifficulty(teacherDifficulty(this.searchDepth));
    }

    public Decision chooseMove(Bord bord, String player, String opponent, boolean training) {
        List<List<int[]>> legalMoves = moveProvider.getLegalMoves(bord, player, opponent);
        if (legalMoves.isEmpty()) {
            return null;
        }

        double[] features = boardFeatures.encode(bord, player, opponent);
        List<int[]> teacherMove = chooseTeacherMove(bord, player, opponent);
        if (teacherMove != null && shouldTrustTeacher()) {
            return new Decision(features, teacherMove);
        }

        if (training && model.getGamesTrained() >= 5000 && random.nextDouble() < model.getExplorationRate()) {
            return new Decision(features, moveProvider.copyMovement(legalMoves.get(random.nextInt(legalMoves.size()))));
        }

        List<int[]> bestMove = legalMoves.get(0);
        double bestValue = Double.NEGATIVE_INFINITY;
        SimulationState savedState = saveSimulationState(bord);

        for (List<int[]> movement : legalMoves) {
            try {
                moveProvider.applyMove(bord, player, movement);
                double value = search(bord, searchDepth - 1, false, player, opponent, -2, 2);
                value += tacticalMoveScore(movement) * 0.02;
                if (value > bestValue) {
                    bestValue = value;
                    bestMove = movement;
                }
            } catch (Exception ignored) {
                // Skip invalid generated moves.
            } finally {
                restoreSimulationState(bord, savedState);
            }
        }

        return new Decision(features, moveProvider.copyMovement(bestMove));
    }

    private boolean shouldTrustTeacher() {
        return model.getGamesTrained() < 10000 || random.nextDouble() < 0.70;
    }

    private Computer.AiDifficulty teacherDifficulty(int depth) {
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

    private List<int[]> chooseTeacherMove(Bord bord, String player, String opponent) {
        SimulationState savedState = saveSimulationState(bord);
        try {
            List<int[]> movement = teacher.play(bord, player, opponent);
            return moveProvider.copyMovement(movement);
        } catch (Exception e) {
            return null;
        } finally {
            restoreSimulationState(bord, savedState);
        }
    }

    public double evaluateFuture(Bord bord, String player, String opponent) {
        return search(bord, Math.max(0, searchDepth - 1), true, player, opponent, -2, 2);
    }

    private double search(Bord bord, int depth, boolean playerTurn, String player, String opponent, double alpha, double beta) {
        if (depth == 0 || bord.getScore(player) >= 30 || bord.getScore(opponent) >= 30) {
            return evaluateBoard(bord, player, opponent);
        }

        String attacker = playerTurn ? player : opponent;
        String victim = playerTurn ? opponent : player;
        List<List<int[]>> legalMoves = moveProvider.getLegalMoves(bord, attacker, victim);
        if (legalMoves.isEmpty()) {
            return playerTurn ? -1.0 : 1.0;
        }

        SimulationState savedState = saveSimulationState(bord);
        if (playerTurn) {
            double best = -2;
            for (List<int[]> movement : legalMoves) {
                try {
                    moveProvider.applyMove(bord, attacker, movement);
                    best = Math.max(best, search(bord, depth - 1, false, player, opponent, alpha, beta));
                    alpha = Math.max(alpha, best);
                } catch (Exception ignored) {
                    best = Math.max(best, -1);
                } finally {
                    restoreSimulationState(bord, savedState);
                }
                if (beta <= alpha) {
                    break;
                }
            }
            return best;
        }

        double best = 2;
        for (List<int[]> movement : legalMoves) {
            try {
                moveProvider.applyMove(bord, attacker, movement);
                best = Math.min(best, search(bord, depth - 1, true, player, opponent, alpha, beta));
                beta = Math.min(beta, best);
            } catch (Exception ignored) {
                best = Math.min(best, 1);
            } finally {
                restoreSimulationState(bord, savedState);
            }
            if (beta <= alpha) {
                break;
            }
        }
        return best;
    }

    private double evaluateBoard(Bord bord, String player, String opponent) {
        if (bord.getScore(player) >= 30) {
            return 1.0;
        }
        if (bord.getScore(opponent) >= 30) {
            return -1.0;
        }

        double learnedWeight = Math.min(0.70, model.getGamesTrained() / 10000.0);
        double learned = model.predict(boardFeatures.encode(bord, player, opponent));
        double heuristic = heuristicScore(bord, player, opponent);
        return clamp(learned * learnedWeight + heuristic * (1 - learnedWeight));
    }

    private double heuristicScore(Bord bord, String player, String opponent) {
        double material = materialScore(bord, player, opponent) * 0.07;
        double score = (bord.getScore(player) - bord.getScore(opponent)) / 30.0;
        double mobility = (
            moveProvider.getLegalMoves(bord, player, opponent).size()
                - moveProvider.getLegalMoves(bord, opponent, player).size()
        ) * 0.015;
        return clamp(material + score + mobility + promotionScore(bord, player, opponent));
    }

    private double materialScore(Bord bord, String player, String opponent) {
        double score = 0;
        for (List<Piece> row : bord.arrangedBord) {
            for (Piece piece : row) {
                if (piece.team.equals(player)) {
                    score += piece.superPrivilege ? 2.2 : 1.0;
                } else if (piece.team.equals(opponent)) {
                    score -= piece.superPrivilege ? 2.2 : 1.0;
                }
            }
        }
        return score;
    }

    private double promotionScore(Bord bord, String player, String opponent) {
        double score = 0;
        for (int row = 0; row < bord.arrangedBord.size(); row++) {
            for (int col = 0; col < bord.arrangedBord.get(row).size(); col++) {
                Piece piece = bord.arrangedBord.get(row).get(col);
                if (piece.superPrivilege) {
                    continue;
                }
                if (piece.team.equals(player)) {
                    score += player.equals(bord.player1) ? row * 0.01 : (11 - row) * 0.01;
                } else if (piece.team.equals(opponent)) {
                    score -= opponent.equals(bord.player1) ? row * 0.01 : (11 - row) * 0.01;
                }
            }
        }
        return score;
    }

    private double tacticalMoveScore(List<int[]> movement) {
        if (movement.isEmpty()) {
            return 0;
        }
        int[] start = movement.get(0);
        int[] end = movement.get(movement.size() - 1);
        double score = (movement.size() - 1) * 30;
        score += Math.max(0, 12 - Math.abs(end[0] - 5) - Math.abs(end[1] - 5));
        score += (end[0] == 0 || end[0] == 11 || end[1] == 0 || end[1] == 11) ? 6 : 0;
        score += Math.max(0, end[0] - start[0]) * 8;
        return score;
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

    private double clamp(double value) {
        return Math.max(-1.0, Math.min(1.0, value));
    }
}
