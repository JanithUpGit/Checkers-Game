package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Computer;

public class EvaluationMatchRunner {
    private static final int DEFAULT_GAMES = 100;
    private static final int MAX_TURNS = 140;

    public static void main(String[] args) throws Exception {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_GAMES;
        MatchStats stats = new MatchStats();

        for (int game = 1; game <= games; game++) {
            boolean trainedStarts = game % 2 == 1;
            MatchResult result = playMatch(trainedStarts);
            stats.record(result);

            if (game % 10 == 0 || game == games) {
                System.out.println(stats.format(game, games));
            }
        }
    }

    private static MatchResult playMatch(boolean trainedStarts) throws Exception {
        Bord bord = new Bord("Computer", "janith");
        Computer trainedAi = new Computer();
        Computer baseAi = new Computer();
        trainedAi.setDifficulty(Computer.AiDifficulty.NORMAL);
        baseAi.setDifficulty(Computer.AiDifficulty.NORMAL);
        trainedAi.setDecisionLoggingEnabled(false);
        baseAi.setDecisionLoggingEnabled(false);
        trainedAi.setTrainedEvaluatorEnabled(true);
        baseAi.setTrainedEvaluatorEnabled(false);

        String trainedPlayer = trainedStarts ? bord.player1 : bord.player2;
        String basePlayer = trainedStarts ? bord.player2 : bord.player1;
        boolean player1Turn = true;
        int turnsPlayed = 0;

        for (int turn = 0; turn < MAX_TURNS; turn++) {
            if (bord.getScore(bord.player1) >= 30 || bord.getScore(bord.player2) >= 30) {
                break;
            }

            try {
                boolean trainedTurn = (player1Turn && trainedStarts) || (!player1Turn && !trainedStarts);
                if (trainedTurn) {
                    trainedAi.play(bord, trainedPlayer, basePlayer);
                } else {
                    baseAi.play(bord, basePlayer, trainedPlayer);
                }
            } catch (Exception ignored) {
                break;
            }
            player1Turn = !player1Turn;
            turnsPlayed++;
        }

        int trainedScore = bord.getScore(trainedPlayer);
        int baseScore = bord.getScore(basePlayer);
        MatchResult result = new MatchResult();
        result.turns = turnsPlayed;
        result.trainedStarts = trainedStarts;
        result.scoreMargin = trainedScore - baseScore;
        if (trainedScore == baseScore) {
            result.outcome = 0;
        } else {
            result.outcome = trainedScore > baseScore ? 1 : -1;
        }
        return result;
    }

    private static class MatchResult {
        int outcome;
        int turns;
        int scoreMargin;
        boolean trainedStarts;
    }

    private static class MatchStats {
        int trainedWins;
        int baseWins;
        int draws;
        int trainedStarts;
        int trainedStartWins;
        int trainedSecondWins;
        int trainedStartLosses;
        int trainedSecondLosses;
        int totalMargin;
        int totalTurns;

        void record(MatchResult result) {
            if (result.trainedStarts) {
                trainedStarts++;
            }
            if (result.outcome > 0) {
                trainedWins++;
                if (result.trainedStarts) {
                    trainedStartWins++;
                } else {
                    trainedSecondWins++;
                }
            } else if (result.outcome < 0) {
                baseWins++;
                if (result.trainedStarts) {
                    trainedStartLosses++;
                } else {
                    trainedSecondLosses++;
                }
            } else {
                draws++;
            }
            totalMargin += result.scoreMargin;
            totalTurns += result.turns;
        }

        String format(int game, int totalGames) {
            double played = Math.max(1, game);
        int trainedSecondGames = game - trainedStarts;
            int trainedStartDraws = trainedStarts - trainedStartWins - trainedStartLosses;
            int trainedSecondDraws = trainedSecondGames - trainedSecondWins - trainedSecondLosses;
            return String.format(
                "eval games: %d/%d | trained win: %.1f%% | base win: %.1f%% | draw: %.1f%% | avg margin: %.2f | trained p1 W/D/L: %d/%d/%d | trained p2 W/D/L: %d/%d/%d | avg turns: %.1f",
                game,
                totalGames,
                trainedWins * 100.0 / played,
                baseWins * 100.0 / played,
                draws * 100.0 / played,
                totalMargin / played,
                trainedStartWins,
                trainedStartDraws,
                trainedStartLosses,
                trainedSecondWins,
                trainedSecondDraws,
                trainedSecondLosses,
                totalTurns / played
            );
        }
    }
}
