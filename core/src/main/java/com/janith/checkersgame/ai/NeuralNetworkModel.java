package com.janith.checkersgame.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

public class NeuralNetworkModel {
    private static final int INPUTS = BoardFeatures.SIZE;
    private static final int HIDDEN = 64;
    private double[][] inputWeights;
    private double[] hiddenBias;
    private double[] outputWeights;
    private double outputBias;
    private double learningRate = 0.01;
    private double explorationRate = 0.25;
    private double minimumExplorationRate = 0.03;
    private double explorationDecay = 0.998;
    private int gamesTrained;

    public NeuralNetworkModel() {
        initialize();
    }

    public double predict(double[] inputs) {
        double[] hidden = hiddenValues(inputs);
        double output = outputBias;
        for (int i = 0; i < HIDDEN; i++) {
            output += hidden[i] * outputWeights[i];
        }
        return Math.tanh(output);
    }

    public void train(double[] inputs, double target) {
        target = clamp(target);
        double[] hidden = hiddenValues(inputs);
        double rawOutput = outputBias;
        for (int i = 0; i < HIDDEN; i++) {
            rawOutput += hidden[i] * outputWeights[i];
        }

        double prediction = Math.tanh(rawOutput);
        double outputError = (target - prediction) * (1 - prediction * prediction);

        for (int i = 0; i < HIDDEN; i++) {
            double hiddenError = outputError * outputWeights[i] * (1 - hidden[i] * hidden[i]);
            outputWeights[i] += learningRate * outputError * hidden[i];
            for (int j = 0; j < INPUTS; j++) {
                inputWeights[i][j] += learningRate * hiddenError * inputs[j];
            }
            hiddenBias[i] += learningRate * hiddenError;
        }
        outputBias += learningRate * outputError;
    }

    public double getExplorationRate() {
        return explorationRate;
    }

    public int getGamesTrained() {
        return gamesTrained;
    }

    public int getKnownValues() {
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

    public static NeuralNetworkModel load(Path path) throws IOException {
        if (!Files.exists(path)) {
            return new NeuralNetworkModel();
        }

        Gson gson = new GsonBuilder().create();
        try (Reader reader = Files.newBufferedReader(path)) {
            NeuralNetworkModel model = gson.fromJson(reader, NeuralNetworkModel.class);
            if (model == null || model.inputWeights == null) {
                return new NeuralNetworkModel();
            }
            return model;
        }
    }

    private void initialize() {
        Random random = new Random();
        inputWeights = new double[HIDDEN][INPUTS];
        hiddenBias = new double[HIDDEN];
        outputWeights = new double[HIDDEN];
        for (int i = 0; i < HIDDEN; i++) {
            for (int j = 0; j < INPUTS; j++) {
                inputWeights[i][j] = randomWeight(random, INPUTS);
            }
            outputWeights[i] = randomWeight(random, HIDDEN);
        }
    }

    private double[] hiddenValues(double[] inputs) {
        double[] hidden = new double[HIDDEN];
        for (int i = 0; i < HIDDEN; i++) {
            double value = hiddenBias[i];
            for (int j = 0; j < INPUTS; j++) {
                value += inputs[j] * inputWeights[i][j];
            }
            hidden[i] = Math.tanh(value);
        }
        return hidden;
    }

    private double randomWeight(Random random, int fanIn) {
        return (random.nextDouble() * 2 - 1) / Math.sqrt(fanIn);
    }

    private double clamp(double value) {
        return Math.max(-1.0, Math.min(1.0, value));
    }
}
