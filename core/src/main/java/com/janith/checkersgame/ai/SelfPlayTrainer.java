package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Computer;

import java.util.ArrayList;
import java.util.List;

public class SelfPlayTrainer {
    private static final int DEFAULT_GAMES = 250;
    private static final int MAX_TURNS = 140;
    private static final double DEFAULT_LEARNING_RATE = 0.08;
    private static final String DEFAULT_OUTPUT_PATH = "ai-training/trained-evaluator.json";

    public static void main(String[] args) throws Exception {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_GAMES;
        double learningRate = args.length > 1 ? Double.parseDouble(args[1]) : DEFAULT_LEARNING_RATE;
        String outputPath = args.length > 2 ? args[2] : DEFAULT_OUTPUT_PATH;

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
            GameRecord record = playGame(extractor);
            stats.record(record);
            for (BoardFeatures features : record.computerPositions) {
                evaluator.train(features, record.resultForComputer, learningRate);
            }
            for (BoardFeatures features : record.humanPositions) {
                evaluator.train(features, -record.resultForComputer, learningRate);
            }
            evaluator.recordTrainedGame();

            if (game % 25 == 0 || game == games) {
                evaluator.save(outputPath);
                System.out.println(stats.format(game, games, learningRate, outputPath));
            }
        }

        evaluator.save(outputPath);
        System.out.println("saved trained evaluator: " + outputPath);
    }

    private static GameRecord playGame(BoardFeatureExtractor extractor) throws Exception {
        Bord bord = new Bord("Computer", "janith");
        Computer computerSide = new Computer();
        Computer humanSide = new Computer();
        computerSide.setDifficulty(Computer.AiDifficulty.NORMAL);
        humanSide.setDifficulty(Computer.AiDifficulty.NORMAL);
        computerSide.setDecisionLoggingEnabled(false);
        humanSide.setDecisionLoggingEnabled(false);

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
        int turns;
    }

    private static class TrainingStats {
        int wins;
        int losses;
        int draws;
        int totalTurns;

        void record(GameRecord record) {
            if (record.resultForComputer > 0) {
                wins++;
            } else if (record.resultForComputer < 0) {
                losses++;
            } else {
                draws++;
            }
            totalTurns += record.turns;
        }

        String format(int game, int totalGames, double learningRate, String outputPath) {
            double played = Math.max(1, game);
            return String.format(
                "trained games: %d/%d | win: %.1f%% | loss: %.1f%% | draw: %.1f%% | lr: %.4f | avg turns: %.1f | checkpoint: %s",
                game,
                totalGames,
                wins * 100.0 / played,
                losses * 100.0 / played,
                draws * 100.0 / played,
                learningRate,
                totalTurns / played,
                outputPath
            );
        }
    }
}
