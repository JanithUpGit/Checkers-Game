package com.janith.checkersgame.ai;

import com.google.gson.Gson;
import com.janith.checkersgame.Bord;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

public class HumanGameRecorder {
    private static final String DEFAULT_OUTPUT_PATH = "ai-training/human-games.jsonl";

    private final BoardFeatureExtractor extractor = new BoardFeatureExtractor();
    private final List<RecordedPosition> positions = new ArrayList<>();
    private final String outputPath;
    private boolean saved;

    public HumanGameRecorder() {
        this(DEFAULT_OUTPUT_PATH);
    }

    public HumanGameRecorder(String outputPath) {
        this.outputPath = outputPath;
    }

    public void recordPosition(Bord bord, String player, String opponent) {
        if (saved) {
            return;
        }
        RecordedPosition position = new RecordedPosition();
        position.features = extractor.extract(bord, player, opponent);
        position.player = player;
        positions.add(position);
    }

    public void finish(Bord bord) {
        if (saved || positions.isEmpty()) {
            return;
        }
        saved = true;
        int computerScore = bord.getScore(bord.player1);
        int humanScore = bord.getScore(bord.player2);
        double computerTarget = target(computerScore - humanScore);
        double humanTarget = -computerTarget;

        File file = new File(outputPath);
        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }

        Gson gson = new Gson();
        try (Writer writer = new FileWriter(file, true)) {
            for (RecordedPosition position : positions) {
                position.target = position.player.equals(bord.player1) ? computerTarget : humanTarget;
                writer.write(gson.toJson(position));
                writer.write(System.lineSeparator());
            }
        } catch (IOException e) {
            System.out.println("Human game recording failed: " + e.getMessage());
        }
    }

    private double target(int scoreMargin) {
        if (scoreMargin == 0) {
            return 0;
        }
        return Math.tanh(scoreMargin / 8.0);
    }

    public static class RecordedPosition {
        public String player;
        public BoardFeatures features;
        public double target;
    }
}
