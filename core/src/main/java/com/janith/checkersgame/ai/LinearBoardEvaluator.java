package com.janith.checkersgame.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.janith.checkersgame.Bord;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;

public class LinearBoardEvaluator {
    private static final int SCORE_SCALE = 420;
    private static final int SCORE_CAP = 360;
    private static final String[] DEFAULT_MODEL_PATHS = {
        "ai-training/trained-evaluator.json",
        "core/ai-training/trained-evaluator.json"
    };

    private final BoardFeatureExtractor extractor = new BoardFeatureExtractor();
    private Model model;

    public LinearBoardEvaluator() {
        this.model = loadDefaultModel();
    }

    public LinearBoardEvaluator(Model model) {
        this.model = model;
    }

    public boolean isEnabled() {
        return model != null && model.weights != null;
    }

    public int evaluate(Bord bord, String player, String opponent) {
        if (!isEnabled()) {
            return 0;
        }
        double value = perspectiveValue(bord, player, opponent);
        int score = (int) Math.round(value * SCORE_SCALE);
        return Math.max(-SCORE_CAP, Math.min(SCORE_CAP, score));
    }

    public double perspectiveValue(Bord bord, String player, String opponent) {
        if (!isEnabled()) {
            return 0;
        }
        double playerValue = predict(extractor.extract(bord, player, opponent));
        double opponentValue = predict(extractor.extract(bord, opponent, player));
        return Math.max(-1.0, Math.min(1.0, (playerValue - opponentValue) * 0.5));
    }

    public double predict(BoardFeatures features) {
        if (!isEnabled()) {
            return 0;
        }
        double[] values = features.toArray();
        double total = model.bias;
        for (int i = 0; i < values.length && i < model.weights.length; i++) {
            total += values[i] * model.weights[i];
        }
        return Math.tanh(total);
    }

    public void train(BoardFeatures features, double target, double learningRate) {
        if (model == null) {
            model = Model.createDefault();
        }
        double prediction = predict(features);
        double error = target - prediction;
        double gradient = error * (1.0 - prediction * prediction);
        double[] values = features.toArray();
        for (int i = 0; i < values.length && i < model.weights.length; i++) {
            model.weights[i] += learningRate * gradient * values[i];
        }
        model.bias += learningRate * gradient;
    }

    public void recordTrainedGame() {
        if (model == null) {
            model = Model.createDefault();
        }
        model.gamesTrained++;
    }

    public void save(String path) throws IOException {
        File file = new File(path);
        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        try (Writer writer = new FileWriter(file)) {
            new GsonBuilder().setPrettyPrinting().create().toJson(model, writer);
        }
    }

    public BoardFeatureExtractor getExtractor() {
        return extractor;
    }

    private Model loadDefaultModel() {
        for (String path : DEFAULT_MODEL_PATHS) {
            File file = new File(path);
            if (file.exists()) {
                try (Reader reader = new FileReader(file)) {
                    return new Gson().fromJson(reader, Model.class);
                } catch (IOException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    public static class Model {
        public String name = "linear-checkers-evaluator";
        public int version = 1;
        public long gamesTrained;
        public double bias;
        public double[] weights;

        public static Model createDefault() {
            Model model = new Model();
            model.weights = new double[] {
                1.20,
                0.85,
                0.35,
                0.95,
                0.30,
                0.50,
                0.45,
                0.20
            };
            return model;
        }
    }
}
