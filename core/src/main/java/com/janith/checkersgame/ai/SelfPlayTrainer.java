package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Computer;
import com.google.gson.Gson;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

public class SelfPlayTrainer {
    private static final int DEFAULT_GAMES = 250;
    private static final int MAX_TURNS = 140;
    private static final double DEFAULT_LEARNING_RATE = 0.08;
    private static final double DEFAULT_EXPLORATION_RATE = 0.18;
    private static final double TARGET_MARGIN_SCALE = 8.0;
    private static final String DEFAULT_OUTPUT_PATH = "ai-training/trained-evaluator.json";
    private static final String DEFAULT_HUMAN_DATA_PATH = "ai-training/human-games.jsonl";

    public static void main(String[] args) throws Exception {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_GAMES;
        double learningRate = args.length > 1 ? Double.parseDouble(args[1]) : DEFAULT_LEARNING_RATE;
        String outputPath = args.length > 2 ? args[2] : DEFAULT_OUTPUT_PATH;
        double explorationRate = args.length > 3 ? Double.parseDouble(args[3]) : DEFAULT_EXPLORATION_RATE;
        String humanDataPath = args.length > 4 ? args[4] : DEFAULT_HUMAN_DATA_PATH;

        LinearBoardEvaluator evaluator = new LinearBoardEvaluator(LinearBoardEvaluator.Model.createDefault());
        BoardFeatureExtractor extractor = evaluator.getExtractor();
        TrainingStats stats = new TrainingStats();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                evaluator.save(outputPath);
                System.out.println();
                System.out.println("checkpoint saved on shutdown: " + outputPath);
            } catch (Exception ignored) {
            }
        }));

        for (int game = 1; game <= games; game++) {
            GameRecord record = playGame(extractor, explorationRate);
            stats.record(record);
            double computerTarget = stats.sideAdjustedTarget(record.scoreMargin);
            for (BoardFeatures features : record.computerPositions) {
                evaluator.train(features, computerTarget, learningRate);
            }
            for (BoardFeatures features : record.humanPositions) {
                evaluator.train(features, -computerTarget, learningRate);
            }
            evaluator.recordTrainedGame();

            if (game % 25 == 0 || game == games) {
                evaluator.save(outputPath);
                System.out.println(stats.format(game, games, learningRate, explorationRate, outputPath));
            }
        }

        int humanPositions = trainFromHumanGames(evaluator, humanDataPath, learningRate);
        if (humanPositions > 0) {
            evaluator.save(outputPath);
            System.out.println("trained from human positions: " + humanPositions + " | data: " + humanDataPath);
        }

        evaluator.save(outputPath);
        System.out.println("saved trained evaluator: " + outputPath);
    }

    private static int trainFromHumanGames(LinearBoardEvaluator evaluator, String path, double learningRate) {
        File file = new File(path);
        if (!file.exists()) {
            return 0;
        }

        int count = 0;
        Gson gson = new Gson();
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) {
                    continue;
                }
                HumanGameRecorder.RecordedPosition position = gson.fromJson(line, HumanGameRecorder.RecordedPosition.class);
                if (position != null && position.features != null) {
                    evaluator.train(position.features, position.target, learningRate * 0.6);
                    count++;
                }
            }
        } catch (Exception e) {
            System.out.println("human training data skipped: " + e.getMessage());
        }
        return count;
    }

    private static GameRecord playGame(BoardFeatureExtractor extractor, double explorationRate) throws Exception {
        Bord bord = new Bord("Computer", "janith");
        Computer computerSide = new Computer();
        Computer humanSide = new Computer();
        computerSide.setDifficulty(Computer.AiDifficulty.NORMAL);
        humanSide.setDifficulty(Computer.AiDifficulty.NORMAL);
        computerSide.setDecisionLoggingEnabled(false);
        humanSide.setDecisionLoggingEnabled(false);
        computerSide.setTrainedEvaluatorEnabled(false);
        humanSide.setTrainedEvaluatorEnabled(false);
        computerSide.setExploration(explorationRate, 4);
        humanSide.setExploration(explorationRate, 4);

        GameRecord record = new GameRecord();
        boolean computerTurn = true;

        for (int turn = 0; turn < MAX_TURNS; turn++) {
            if (bord.getScore(bord.player1) >= 30 || bord.getScore(bord.player2) >= 30) {
                break;
            }

            try {
                if (computerTurn) {
                    record.computerPositions.add(extractor.extract(bord, bord.player1, bord.player2));
                    computerSide.play(bord, bord.player1, bord.player2);
                } else {
                    record.humanPositions.add(extractor.extract(bord, bord.player2, bord.player1));
                    humanSide.play(bord, bord.player2, bord.player1);
                }
            } catch (Exception ignored) {
                break;
            }
            computerTurn = !computerTurn;
        }

        int computerScore = bord.getScore(bord.player1);
        int humanScore = bord.getScore(bord.player2);
        record.turns = record.computerPositions.size() + record.humanPositions.size();
        record.scoreMargin = computerScore - humanScore;
        if (computerScore == humanScore) {
            record.resultForComputer = 0;
        } else {
            record.resultForComputer = computerScore > humanScore ? 1 : -1;
        }
        return record;
    }

    private static class GameRecord {
        List<BoardFeatures> computerPositions = new ArrayList<>();
        List<BoardFeatures> humanPositions = new ArrayList<>();
        double resultForComputer;
        int scoreMargin;
        int turns;
    }

    private static class TrainingStats {
        int wins;
        int losses;
        int draws;
        int totalTurns;
        int totalScoreMargin;

        void record(GameRecord record) {
            if (record.resultForComputer > 0) {
                wins++;
            } else if (record.resultForComputer < 0) {
                losses++;
            } else {
                draws++;
            }
            totalTurns += record.turns;
            totalScoreMargin += record.scoreMargin;
        }

        double sideAdjustedTarget(int scoreMargin) {
            double adjustedMargin = scoreMargin - averageScoreMargin();
            return Math.tanh(adjustedMargin / TARGET_MARGIN_SCALE);
        }

        double averageScoreMargin() {
            int played = wins + losses + draws;
            if (played == 0) {
                return 0;
            }
            return totalScoreMargin / (double) played;
        }

        String format(int game, int totalGames, double learningRate, double explorationRate, String outputPath) {
            double played = Math.max(1, game);
            return String.format(
                "trained games: %d/%d | p1 win: %.1f%% | p2 win: %.1f%% | draw: %.1f%% | avg margin: %.2f | lr: %.4f | explore: %.2f | avg turns: %.1f | checkpoint: %s",
                game,
                totalGames,
                wins * 100.0 / played,
                losses * 100.0 / played,
                draws * 100.0 / played,
                averageScoreMargin(),
                learningRate,
                explorationRate,
                totalTurns / played,
                outputPath
            );
        }
    }
}
