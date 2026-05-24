package com.janith.checkersgame.ai;

import java.nio.file.Path;
import java.nio.file.Paths;

public class AiTrainer {
    public static void main(String[] args) throws Exception {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : 1000;
        Path output = args.length > 1 ? Paths.get(args[1]) : Paths.get("ai-training", "q-values.json");
        TrainingGame.OpponentType opponentType = args.length > 2
            ? TrainingGame.OpponentType.from(args[2])
            : TrainingGame.OpponentType.RANDOM;
        boolean watch = args.length > 3 && Boolean.parseBoolean(args[3]);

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
}
