package com.janith.checkersgame.ai;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class AiTrainer {
    private enum ModelType {
        Q,
        NEURAL,
        NEURAL_MINIMAX,
        NEURAL_QTABLE,
        EVAL_NEURAL_MINIMAX;

        static ModelType from(String value) {
            if (value == null) {
                return Q;
            }
            try {
                return ModelType.valueOf(value.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return Q;
            }
        }
    }

    public static void main(String[] args) throws Exception {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : 1000;
        Path output = args.length > 1 ? Paths.get(args[1]) : Paths.get("ai-training", "q-values.json");
        TrainingGame.OpponentType opponentType = args.length > 2
            ? TrainingGame.OpponentType.from(args[2])
            : TrainingGame.OpponentType.RANDOM;
        boolean watch = args.length > 3 && Boolean.parseBoolean(args[3]);
        ModelType modelType = args.length > 4 ? ModelType.from(args[4]) : ModelType.Q;
        int searchDepth = args.length > 5 ? Integer.parseInt(args[5]) : 2;

        if (modelType == ModelType.NEURAL) {
            trainNeural(games, output, opponentType, watch, searchDepth);
        } else if (modelType == ModelType.NEURAL_MINIMAX) {
            trainNeuralMinimax(games, output, watch, searchDepth, true);
        } else if (modelType == ModelType.NEURAL_QTABLE) {
            trainNeuralQTable(games, output, watch, searchDepth);
        } else if (modelType == ModelType.EVAL_NEURAL_MINIMAX) {
            trainNeuralMinimax(games, output, watch, searchDepth, false);
        } else {
            trainQ(games, output, opponentType, watch);
        }
    }

    private static void trainQ(int games, Path output, TrainingGame.OpponentType opponentType, boolean watch) throws Exception {
        QLearningModel model = QLearningModel.load(output);
        TrainingGame trainingGame = new TrainingGame(model, opponentType, watch);

        int wins = 0;
        int losses = 0;
        int draws = 0;
        double reward = 0;

        for (int game = 1; game <= games; game++) {
            TrainingGame.Result result = trainingGame.play();
            reward += result.totalReward;

            if (result.winner.equals("Computer")) {
                wins++;
            } else if (result.winner.equals("janith")) {
                losses++;
            } else {
                draws++;
            }

            if (game == 1 || game % 25 == 0 || game == games) {
                printProgress(game, games, wins, losses, draws, reward, model);
            }
        }

        model.save(output);
        System.out.println("Saved learning data to: " + output.toAbsolutePath());
    }

    private static void trainNeural(
        int games,
        Path output,
        TrainingGame.OpponentType opponentType,
        boolean watch,
        int searchDepth
    ) throws Exception {
        NeuralNetworkModel model = NeuralNetworkModel.load(output);
        QLearningModel qTeacherModel = QLearningModel.load(resolveQTeacherPath(output));
        NeuralTrainingGame trainingGame = new NeuralTrainingGame(model, qTeacherModel, opponentType, watch, searchDepth);

        int wins = 0;
        int losses = 0;
        int draws = 0;
        double reward = 0;

        for (int game = 1; game <= games; game++) {
            NeuralTrainingGame.Result result = trainingGame.play();
            reward += result.totalReward;

            if (result.winner.equals("Computer")) {
                wins++;
            } else if (result.winner.equals("janith")) {
                losses++;
            } else {
                draws++;
            }

            if (game == 1 || game % 25 == 0 || game == games) {
                printProgress(game, games, wins, losses, draws, reward, model);
            }
        }

        model.save(output);
        System.out.println("Saved neural learning data to: " + output.toAbsolutePath());
    }

    private static void trainNeuralMinimax(int games, Path output, boolean watch, int searchDepth, boolean training) throws Exception {
        NeuralNetworkModel model = NeuralNetworkModel.load(output);
        NeuralMinimaxTrainingGame trainingGame = new NeuralMinimaxTrainingGame(model, watch, searchDepth, training);

        int wins = 0;
        int losses = 0;
        int draws = 0;
        double reward = 0;

        for (int game = 1; game <= games; game++) {
            NeuralMinimaxTrainingGame.Result result = trainingGame.play();
            reward += result.totalReward;

            if (result.winner.equals("Computer")) {
                wins++;
            } else if (result.winner.equals("janith")) {
                losses++;
            } else {
                draws++;
            }

            if (game == 1 || game % 25 == 0 || game == games) {
                printProgress(game, games, wins, losses, draws, reward, model);
            }
        }

        if (training) {
            model.save(output);
            System.out.println("Saved neural minimax learning data to: " + output.toAbsolutePath());
        } else {
            System.out.println("Evaluation only. Neural minimax data was not changed: " + output.toAbsolutePath());
        }
    }

    private static void trainNeuralQTable(int games, Path output, boolean watch, int searchDepth) throws Exception {
        NeuralNetworkModel model = NeuralNetworkModel.load(output);
        QLearningModel qTableModel = QLearningModel.load(resolveQTeacherPath(output));
        NeuralQTableTrainingGame trainingGame = new NeuralQTableTrainingGame(model, qTableModel, watch, searchDepth);

        int wins = 0;
        int losses = 0;
        int draws = 0;
        double reward = 0;

        for (int game = 1; game <= games; game++) {
            NeuralQTableTrainingGame.Result result = trainingGame.play();
            reward += result.totalReward;

            if (result.winner.equals(result.neuralPlayer)) {
                wins++;
            } else if (result.winner.equals(result.qTablePlayer)) {
                losses++;
            } else {
                draws++;
            }

            if (game == 1 || game % 25 == 0 || game == games) {
                printProgress(game, games, wins, losses, draws, reward, model);
            }
        }

        model.save(output);
        System.out.println("Saved neural vs Q-table learning data to: " + output.toAbsolutePath());
    }

    private static Path resolveQTeacherPath(Path neuralOutput) {
        Path sibling = neuralOutput.resolveSibling("q-values.json");
        if (Files.exists(sibling)) {
            return sibling;
        }

        Path rootTrainingFile = Paths.get("..", "ai-training", "q-values.json");
        if (Files.exists(rootTrainingFile)) {
            return rootTrainingFile;
        }

        return Paths.get("ai-training", "q-values.json");
    }

    private static void printProgress(int game, int games, int wins, int losses, int draws, double reward, QLearningModel model) {
        double winRate = wins * 100.0 / Math.max(1, game);
        System.out.println(
            "Training game " + game + "/" + games
                + " | wins=" + wins
                + " losses=" + losses
                + " draws=" + draws
                + " winRate=" + String.format("%.1f", winRate) + "%"
                + " qValues=" + model.getKnownValues()
                + " exploration=" + String.format("%.3f", model.getExplorationRate())
                + " reward=" + String.format("%.1f", reward)
        );
    }

    private static void printProgress(int game, int games, int wins, int losses, int draws, double reward, NeuralNetworkModel model) {
        double winRate = wins * 100.0 / Math.max(1, game);
        System.out.println(
            "Training game " + game + "/" + games
                + " | wins=" + wins
                + " losses=" + losses
                + " draws=" + draws
                + " winRate=" + String.format("%.1f", winRate) + "%"
                + " neuralGames=" + model.getGamesTrained()
                + " exploration=" + String.format("%.3f", model.getExplorationRate())
                + " reward=" + String.format("%.1f", reward)
        );
    }
}
