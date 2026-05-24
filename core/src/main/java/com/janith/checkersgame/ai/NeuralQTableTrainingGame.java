package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Computer;

import java.util.List;

public class NeuralQTableTrainingGame {
    public static class Result {
        public String winner;
        public String neuralPlayer;
        public String qTablePlayer;
        public int moves;
        public double totalReward;
    }

    private static final int MAX_MOVES = 260;
    private final NeuralNetworkModel model;
    private final BoardFeatures boardFeatures = new BoardFeatures();
    private final LegalMoveProvider moveProvider = new LegalMoveProvider();
    private final QLearningPlayer qTablePlayer;
    private final Computer neuralMinimax = new Computer();
    private final TerminalBoardView boardView = new TerminalBoardView();
    private final boolean watch;
    private double[] pendingFeatures;
    private double pendingTrapReward;
    private String neuralPlayer;
    private String qTablePlayerName;
    private int gamesPlayed;

    public NeuralQTableTrainingGame(
        NeuralNetworkModel model,
        QLearningModel qTableModel,
        boolean watch,
        int searchDepth
    ) {
        this.model = model;
        this.qTablePlayer = new QLearningPlayer(qTableModel, moveProvider);
        this.watch = watch;
        this.neuralMinimax.setLogMovements(false);
        this.neuralMinimax.setDifficulty(difficulty(searchDepth));
        this.neuralMinimax.setAiMode(Computer.AiMode.NEURAL_MINIMAX);
        this.neuralMinimax.setNeuralModel(model);
        this.neuralMinimax.setNeuralEvaluationWeight(neuralWeight(searchDepth));
    }

    public Result play() {
        boolean neuralFirst = gamesPlayed % 2 == 0;
        Bord bord = neuralFirst ? new Bord("Computer", "janith") : new Bord("janith", "Computer");
        neuralPlayer = neuralFirst ? "Computer" : "janith";
        qTablePlayerName = neuralFirst ? "janith" : "Computer";
        Result result = new Result();
        result.winner = "draw";
        result.neuralPlayer = neuralPlayer;
        result.qTablePlayer = qTablePlayerName;
        pendingFeatures = null;
        pendingTrapReward = 0;

        if (watch) {
            System.out.println("\nNew neural+minimax vs Q-table training game.");
            System.out.println("Neural+Minimax=" + neuralPlayer + ", Q-table=" + qTablePlayerName);
            boardView.print(bord);
        }

        for (int moveCount = 1; moveCount <= MAX_MOVES; moveCount++) {
            result.moves = moveCount;
            if (neuralFirst) {
                if (playNeuralMinimaxTurn(bord, result)) {
                    break;
                }
                if (playQTableTurn(bord, result)) {
                    break;
                }
            } else {
                if (playQTableTurn(bord, result)) {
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
        model.finishGame();
        gamesPlayed++;
        return result;
    }

    private boolean playNeuralMinimaxTurn(Bord bord, Result result) {
        pendingFeatures = boardFeatures.encode(bord, neuralPlayer, qTablePlayerName);

        try {
            List<int[]> movement = neuralMinimax.play(bord, neuralPlayer, qTablePlayerName);
            pendingTrapReward = clamp(neuralMinimax.getLastTrapScore() / 500.0);
            if (watch) {
                System.out.println("Neural+Minimax: " + boardView.movementText(movement));
                boardView.print(bord);
            }
        } catch (Exception e) {
            model.train(pendingFeatures, -1);
            result.totalReward -= 1;
            result.winner = qTablePlayerName;
            pendingFeatures = null;
            pendingTrapReward = 0;
            return true;
        }

        if (bord.getScore(neuralPlayer) >= 30) {
            model.train(pendingFeatures, 1);
            result.totalReward += 1;
            result.winner = neuralPlayer;
            pendingFeatures = null;
            pendingTrapReward = 0;
            return true;
        }
        return false;
    }

    private boolean playQTableTurn(Bord bord, Result result) {
        QLearningPlayer.Decision decision = qTablePlayer.chooseMove(bord, qTablePlayerName, neuralPlayer, false);
        if (decision == null) {
            result.winner = neuralPlayer;
            trainPendingMove(bord, result, 1, true);
            return true;
        }

        try {
            moveProvider.applyMove(bord, qTablePlayerName, decision.movement);
            if (watch) {
                System.out.println("Q-table: " + boardView.movementText(decision.movement));
                boardView.print(bord);
            }
        } catch (Exception e) {
            result.winner = neuralPlayer;
            trainPendingMove(bord, result, 1, true);
            return true;
        }

        if (bord.getScore(qTablePlayerName) >= 30) {
            result.winner = qTablePlayerName;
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

        double future = terminal ? 0 : scoreDiffReward(bord);
        double target = clamp(reward + pendingTrapReward + 0.90 * future);
        model.train(pendingFeatures, target);
        neuralMinimax.clearNeuralEvaluationCache();
        result.totalReward += reward + pendingTrapReward;
        pendingFeatures = null;
        pendingTrapReward = 0;
    }

    private double scoreDiffReward(Bord bord) {
        return clamp((bord.getScore(neuralPlayer) - bord.getScore(qTablePlayerName)) / 30.0);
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
        return depth >= 3 ? 1 : 1;
    }

    private double clamp(double value) {
        return Math.max(-1.0, Math.min(1.0, value));
    }
}
