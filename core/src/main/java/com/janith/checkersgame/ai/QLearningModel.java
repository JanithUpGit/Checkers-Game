package com.janith.checkersgame.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class QLearningModel {
    private final Map<String, Double> qValues = new HashMap<>();
    private double learningRate = 0.15;
    private double discount = 0.90;
    private double explorationRate = 0.35;
    private double minimumExplorationRate = 0.05;
    private double explorationDecay = 0.995;
    private int gamesTrained;

    public double get(String state, String action) {
        return qValues.getOrDefault(key(state, action), 0.0);
    }

    public void update(String state, String action, double reward, double nextBestValue) {
        double oldValue = get(state, action);
        double target = reward + discount * nextBestValue;
        double newValue = oldValue + learningRate * (target - oldValue);
        qValues.put(key(state, action), newValue);
    }

    public double bestValue(String state, List<String> actions) {
        if (actions.isEmpty()) {
            return 0.0;
        }

        double best = Double.NEGATIVE_INFINITY;
        for (String action : actions) {
            best = Math.max(best, get(state, action));
        }
        return best == Double.NEGATIVE_INFINITY ? 0.0 : best;
    }

    public double getExplorationRate() {
        return explorationRate;
    }

    public int getKnownValues() {
        return qValues.size();
    }

    public int getGamesTrained() {
        return gamesTrained;
    }

    public void finishGame() {
        gamesTrained++;
        explorationRate = Math.max(minimumExplorationRate, explorationRate * explorationDecay);
    }

    public void save(Path path) throws IOException {
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try (Writer writer = Files.newBufferedWriter(path)) {
            gson.toJson(this, writer);
        }
    }

    public static QLearningModel load(Path path) throws IOException {
        if (!Files.exists(path)) {
            return new QLearningModel();
        }

        Gson gson = new GsonBuilder().create();
        try (Reader reader = Files.newBufferedReader(path)) {
            QLearningModel model = gson.fromJson(reader, QLearningModel.class);
            return model == null ? new QLearningModel() : model;
        }
    }

    private String key(String state, String action) {
        return state + "|" + action;
    }
}
