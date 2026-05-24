package com.janith.checkersgame;

import com.janith.checkersgame.ai.BoardFeatures;
import com.janith.checkersgame.ai.BoardEncoder;
import com.janith.checkersgame.ai.LegalMoveProvider;
import com.janith.checkersgame.ai.NeuralNetworkModel;
import com.janith.checkersgame.ai.QLearningModel;
import com.janith.checkersgame.ai.QLearningPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

public class Computer extends Tools{
    private static final int WIN_SCORE = 100000;
    private static final int INVALID_BRANCH_SCORE = 50000;
    private static final int DEFAULT_NEURAL_EVALUATION_WEIGHT = 80;
    private static final int TRAP_NET_WEIGHT = 140;
    private static final int TRAP_TEMPTATION_BONUS = 35;

    public enum AiMode {
        Q_TABLE("QT"),
        NEURAL("NEURAL"),
        NEURAL_MINIMAX("NUEMIN"),
        MINIMAX("MINMAX");

        private final String label;

        AiMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public enum AiDifficulty {
        EASY(1, 8),
        NORMAL(2, 12),
        HARD(3, 18),
        EXPERT(4, 24);

        final int depth;
        final int maxMoves;

        AiDifficulty(int depth, int maxMoves) {
            this.depth = depth;
            this.maxMoves = maxMoves;
        }
    }

    private AiDifficulty difficulty = AiDifficulty.HARD;
    private AiMode aiMode = AiMode.NEURAL_MINIMAX;
    private boolean logMovements = true;
    private boolean neuralEvaluationEnabled = true;
    private int neuralEvaluationWeight = DEFAULT_NEURAL_EVALUATION_WEIGHT;
    private boolean neuralModelLoadAttempted;
    private NeuralNetworkModel neuralModel;
    private boolean qModelLoadAttempted;
    private QLearningModel qModel;
    private QLearningPlayer qLearningPlayer;
    private final LegalMoveProvider legalMoveProvider = new LegalMoveProvider();
    private final BoardFeatures boardFeatures = new BoardFeatures();
    private final BoardEncoder boardEncoder = new BoardEncoder();
    private final Map<String, Integer> neuralScoreCache = new HashMap<>();
    int captureTopRate;
    int trapTopRate;
    boolean captureFind ;
    public String saveBordJsonForFreeMovement;
    Police newpolice = new Police();

    public boolean lastMovementIsTrap = false;
    private int lastTrapScore;

    private static class SimulationState {
        String bordJson;
        int[] lastMovementEndPosition;
        int[] lastMovementPiecePosition;
        String lastMovementDid;
        boolean lastMovementIsCapture;
        List<int[]> lastDeletedPieces;
    }

    public void setDifficulty(AiDifficulty difficulty) {
        if (difficulty != null) {
            this.difficulty = difficulty;
        }
    }

    public AiMode getAiMode() {
        return aiMode;
    }

    public void setAiMode(AiMode aiMode) {
        if (aiMode != null) {
            this.aiMode = aiMode;
        }
    }

    public void setLogMovements(boolean logMovements) {
        this.logMovements = logMovements;
    }

    public void setNeuralEvaluationEnabled(boolean neuralEvaluationEnabled) {
        this.neuralEvaluationEnabled = neuralEvaluationEnabled;
    }

    public void setNeuralEvaluationWeight(int neuralEvaluationWeight) {
        this.neuralEvaluationWeight = Math.max(0, neuralEvaluationWeight);
        this.neuralScoreCache.clear();
    }

    public void setNeuralModel(NeuralNetworkModel neuralModel) {
        this.neuralModel = neuralModel;
        this.neuralModelLoadAttempted = true;
        this.neuralScoreCache.clear();
    }

    public void clearNeuralEvaluationCache() {
        this.neuralScoreCache.clear();
    }

    public int getLastTrapScore() {
        return lastTrapScore;
    }

    public List<int[]> findBestCapture(Bord bord , List<List<int[]>> autoCaptures,String attacker,String victim)throws Exception{
        this.captureTopRate = -1;
        List<int[]> topOne = new ArrayList<>();
        this.captureFind = false;
        if(!autoCaptures.isEmpty()) {
            bord.saveBordJson = bord.savaBordJson();
            Tools newTools = new Tools();
            List<int[]> cCapture;
            int numOfCapturedPieces;
            int numOfLostPieces;
            int topCapture = 0;
            for (int i = 0 ; i < autoCaptures.size();i++) {
                newpolice.checkPoint1(bord,attacker); // police

                // fist attack

                arrayMove(bord, attacker, autoCaptures.get(i).stream().map(array -> Arrays.copyOf(array, array.length)).collect(Collectors.toList()));
                newpolice.checkPoint2(bord,bord.lastMovementEndPosition,bord.lastMovementDid,bord.lastMovementIsCapture); // police

                // return attack

                List<int[]>pCapture = findMaxLenList( newTools.collectAllCapture(bord, newTools.findCapturePieces(bord, victim, attacker), victim, attacker),bord);
                numOfLostPieces = captureValueCount(bord,pCapture); // ***
                newpolice.checkPoint1(bord,victim); // police

                if (numOfLostPieces > 0) {
                    numOfLostPieces -= 1;

                    arrayMove(bord, victim, pCapture);
                }else {
                    arrayMove(bord, victim,findBestfreemovement(bord,newTools.scanMoveablePieces(bord,victim),victim,attacker));
                }

                newpolice.checkPoint2(bord,bord.lastMovementEndPosition,bord.lastMovementDid,bord.lastMovementIsCapture); // police

                // second attack

                cCapture = findMaxLenList(newTools.collectAllCapture(bord, newTools.findCapturePieces(bord, attacker, victim), attacker, victim),bord);
                numOfCapturedPieces = (captureValueCount(bord,cCapture)) + (captureValueCount(bord, autoCaptures.get(i)) - 1);// ***
                if (!cCapture.isEmpty()) numOfCapturedPieces -= 1;
                if(captureTopRate < numOfCapturedPieces - numOfLostPieces) {
                    captureFind = true;
                    topCapture = i;
                    captureTopRate = numOfCapturedPieces - numOfLostPieces;
                } else if (captureTopRate  == numOfCapturedPieces - numOfLostPieces) {
                    if(autoCaptures.get(i).get(autoCaptures.get(i).size() - 1)[0] > autoCaptures.get(topCapture).get(autoCaptures.get(topCapture).size() - 1)[0]){
                        topCapture = i;
                    }
                }
                bord.loadBordFromJson(bord.saveBordJson);
            }
            if ((!autoCaptures.isEmpty()) && (!captureFind)){
                this.captureTopRate += 1;
            }
            topOne = autoCaptures.get(topCapture);
        }
        return topOne;
    }

    public List<int[]> findBestfreemovement(Bord bord , List<List<int[]>> freeMovements,String attacker,String victim)throws Exception{
        List<int[]> topOne = new ArrayList<>();
        List<List<int[]>> topmovements = new ArrayList<>();
        if(!freeMovements.isEmpty()) {
            saveBordJsonForFreeMovement = bord.savaBordJson();

            Tools newTools = new Tools();
            int numOfLostPieces;
            int minCapture = 0;
            for (int i = 0 ; i < freeMovements.size();i++) {
                newpolice.checkPoint1(bord,bord.player1); // police

                // first attack

                arrayMove(bord, attacker, freeMovements.get(i).stream().map(array -> Arrays.copyOf(array, array.length)).collect(Collectors.toList()));
                newpolice.checkPoint2(bord,bord.lastMovementEndPosition,bord.lastMovementDid,bord.lastMovementIsCapture); // police

                // return attack

                List<List<int[]>> pCaptures = newTools.collectAllCapture(bord, newTools.findCapturePieces(bord, victim, attacker),victim,attacker);
                numOfLostPieces = captureValueCount(bord,findMaxLenList(pCaptures,bord)); //


                if ( i == 0 || numOfLostPieces < minCapture) {
                    minCapture = numOfLostPieces;
                    topmovements = new ArrayList<>();
                }
                if(numOfLostPieces == minCapture) {
                    topmovements.add(freeMovements.get(i));
                }
                bord.loadBordFromJson(saveBordJsonForFreeMovement);

            }
            topOne = frontPieceMoveFirst(bord,topmovements,attacker);

        }
        return topOne;
    }

    public List<int[]> findATrap(Bord bord , List<List<int[]>> movements,String player1, String player2)throws Exception{
        List<int[]> topOne = new ArrayList<>();
        this.trapTopRate = -1;
        if(!movements.isEmpty()) {
            bord.saveBordJson = bord.savaBordJson();
            Tools newTools = new Tools();
            int topTrap = -1;
            List<int[]> cCapture;
            List<int[]> pCapture;
            int numOfCapturedPieces;
            int numOfLostPieces ;
            for (int i = 0 ; i < movements.size();) {
                newpolice.checkPoint1(bord,player1); // police
                arrayMove(bord,player1, movements.get(i).stream().map(array -> Arrays.copyOf(array, array.length)).collect(Collectors.toList()));
                newpolice.checkPoint2(bord,bord.lastMovementEndPosition,bord.lastMovementDid,bord.lastMovementIsCapture); // police
                List<List<int[]>> maxLenLists = findMaxLenListOrLists( newTools.collectAllCapture(bord, newTools.findCapturePieces(bord,player2, player1),player2,player1));
                //pCapture = findMaxLenListOrLists( newTools.collectAllCapture(bord, newTools.findCapturePieces(bord, bord.player2, bord.player1), bord.player2, bord.player1));
                if (maxLenLists.size() == 1){
                    pCapture = maxLenLists.get(0);
                }
                else {
                    pCapture = new ArrayList<>();
                }
                numOfLostPieces = captureValueCount(bord,pCapture); // ***
                newpolice.checkPoint1(bord,player1); // police
                if (numOfLostPieces > 0) {
                    numOfLostPieces -= 1; // **
                    arrayMove(bord,player2, pCapture);
                }else {
                    List<int[]>best = findBestfreemovement(bord,newTools.scanMoveablePieces(bord,player2),player2,player1);
                    arrayMove(bord,player2,best);
                }
                newpolice.checkPoint2(bord,bord.lastMovementEndPosition,bord.lastMovementDid,bord.lastMovementIsCapture); // police
                cCapture = findMaxLenList(newTools.collectAllCapture(bord,findCapturePieces(bord,player1,player2),player1,player2),bord);
                numOfCapturedPieces = captureValueCount(bord,cCapture); // ***;
                if(!cCapture.isEmpty()) numOfCapturedPieces -=1; // **
                if (captureFind) numOfLostPieces += 1;
                if (numOfCapturedPieces > numOfLostPieces)
                    if (this.trapTopRate < numOfCapturedPieces - numOfLostPieces) {
                        topTrap = i;
                        this.trapTopRate = numOfCapturedPieces - numOfLostPieces;
                    }
                bord.loadBordFromJson(bord.saveBordJson);
                i++;
            }
            if(topTrap != -1){
                topOne = movements.get(topTrap);
            }
        }
        return topOne;
    }

    public List<int[]> getRandomMovement(List<List<int[]>> movements){
        Random random = new Random();
        int randomNumber = random.nextInt(movements.size());
        return movements.get(randomNumber);
    }

    public List<int[]> frontPieceMoveFirst(Bord bord ,List<List<int[]>> movements,String attacker){
        List<List<int[]>> bestMovement = new ArrayList<>();
        if(attacker.equals(bord.player1)) {
            int min = 8;
            for (List<int[]> movement : movements) {
                if (movement.get(0)[0] > min) {
                    min = movement.get(0)[0];
                    bestMovement = new ArrayList<>();
                    bestMovement.add(movement);
                } else if (movement.get(0)[0] == min) {
                    bestMovement.add(movement);
                }
            }
        }
        else {
            int min = 3;
            for (List<int[]> movement : movements) {
                if (movement.get(0)[0] < min) {
                    min = movement.get(0)[0];
                    bestMovement = new ArrayList<>();
                    bestMovement.add(movement);
                } else if (movement.get(0)[0] == min) {
                    bestMovement.add(movement);
                }
            }
        }

        if(bestMovement.isEmpty()){
           return getRandomMovement(movements);
        }else{
            return getRandomMovement(bestMovement);
        }

    }

    private List<int[]> copyMovement(List<int[]> movement) {
        return movement.stream()
            .map(array -> Arrays.copyOf(array, array.length))
            .collect(Collectors.toList());
    }

    private List<int[]> copyIntArrayList(List<int[]> list) {
        if (list == null) {
            return new ArrayList<>();
        }
        return list.stream()
            .map(array -> Arrays.copyOf(array, array.length))
            .collect(Collectors.toList());
    }

    private SimulationState saveSimulationState(Bord bord) {
        SimulationState state = new SimulationState();
        state.bordJson = bord.savaBordJson();
        state.lastMovementEndPosition = bord.lastMovementEndPosition == null ? null : Arrays.copyOf(bord.lastMovementEndPosition, bord.lastMovementEndPosition.length);
        state.lastMovementPiecePosition = bord.lastMovementPiecePosition == null ? null : Arrays.copyOf(bord.lastMovementPiecePosition, bord.lastMovementPiecePosition.length);
        state.lastMovementDid = bord.lastMovementDid;
        state.lastMovementIsCapture = bord.lastMovementIsCapture;
        state.lastDeletedPieces = copyIntArrayList(bord.lastDeletedPieces);
        return state;
    }

    private void restoreSimulationState(Bord bord, SimulationState state) {
        bord.loadBordFromJson(state.bordJson);
        bord.lastMovementEndPosition = state.lastMovementEndPosition == null ? null : Arrays.copyOf(state.lastMovementEndPosition, state.lastMovementEndPosition.length);
        bord.lastMovementPiecePosition = state.lastMovementPiecePosition == null ? null : Arrays.copyOf(state.lastMovementPiecePosition, state.lastMovementPiecePosition.length);
        bord.lastMovementDid = state.lastMovementDid;
        bord.lastMovementIsCapture = state.lastMovementIsCapture;
        bord.lastDeletedPieces = copyIntArrayList(state.lastDeletedPieces);
    }

    private List<List<int[]>> getLegalMovements(Bord bord, String attacker, String victim) {
        Tools tools = new Tools();
        List<List<int[]>> captures = tools.collectAllCapture(
            bord,
            tools.findCapturePieces(bord, attacker, victim),
            attacker,
            victim
        );
        if (!captures.isEmpty()) {
            return captures;
        }
        return tools.scanMoveablePieces(bord, attacker);
    }

    private List<List<int[]>> getSearchMovements(Bord bord, String attacker, String victim, boolean maximizing) {
        List<List<int[]>> legalMovements = new ArrayList<>(getLegalMovements(bord, attacker, victim));
        legalMovements.sort((first, second) -> Integer.compare(
            quickMovementScore(bord, second, attacker, victim, maximizing),
            quickMovementScore(bord, first, attacker, victim, maximizing)
        ));

        if (legalMovements.size() > difficulty.maxMoves) {
            return new ArrayList<>(legalMovements.subList(0, difficulty.maxMoves));
        }
        return legalMovements;
    }

    private int quickMovementScore(Bord bord, List<int[]> movement, String attacker, String victim, boolean maximizing) {
        if (movement.isEmpty()) {
            return Integer.MIN_VALUE;
        }

        int score = (movement.size() - 1) * 80;
        int[] end = movement.get(movement.size() - 1);
        Piece movingPiece = bord.arrangedBord.get(movement.get(0)[0]).get(movement.get(0)[1]);

        if (movingPiece.superPrivilege) {
            score += 120;
        }
        score += centerControlValue(end[0], end[1]);
        score += edgeSafetyValue(end[0], end[1]);
        score += promotionValue(end[0], movingPiece, bord.player1, bord.player2);
        score += getLegalMovements(bord, attacker, victim).size();

        return maximizing ? score : -score;
    }

    public int trapStrategyBonus(Bord bord, List<int[]> movement, String player, String opponent) {
        int netGain = trapNetGain(bord, movement, player, opponent);
        if (netGain <= 0) {
            return 0;
        }
        return netGain * TRAP_NET_WEIGHT + TRAP_TEMPTATION_BONUS;
    }

    private int trapNetGain(Bord bord, List<int[]> movement, String player, String opponent) {
        if (movement == null || movement.isEmpty()) {
            return 0;
        }

        SimulationState originalState = saveSimulationState(bord);
        try {
            arrayMove(bord, player, copyMovement(movement));
            List<List<int[]>> opponentCaptures = getCaptureMovements(bord, opponent, player);
            if (opponentCaptures.isEmpty()) {
                return 0;
            }

            SimulationState afterBaitState = saveSimulationState(bord);
            int bestNetGain = 0;
            for (List<int[]> opponentCapture : opponentCaptures) {
                try {
                    int baitCost = quietCaptureValueCount(bord, opponentCapture);
                    arrayMove(bord, opponent, copyMovement(opponentCapture));
                    int followUpGain = bestCaptureValue(bord, player, opponent);
                    bestNetGain = Math.max(bestNetGain, followUpGain - baitCost);
                } catch (Exception ignored) {
                    // Ignore invalid simulated trap lines.
                } finally {
                    restoreSimulationState(bord, afterBaitState);
                }
            }
            return Math.max(0, bestNetGain);
        } catch (Exception ignored) {
            return 0;
        } finally {
            restoreSimulationState(bord, originalState);
        }
    }

    private int bestCaptureValue(Bord bord, String attacker, String victim) {
        int best = 0;
        for (List<int[]> capture : getCaptureMovements(bord, attacker, victim)) {
            best = Math.max(best, quietCaptureValueCount(bord, capture));
        }
        return best;
    }

    private List<List<int[]>> getCaptureMovements(Bord bord, String attacker, String victim) {
        Tools tools = new Tools();
        return tools.collectAllCapture(
            bord,
            tools.findCapturePieces(bord, attacker, victim),
            attacker,
            victim
        );
    }

    private int quietCaptureValueCount(Bord bord, List<int[]> movement) {
        int count = 0;
        if (movement == null || movement.size() < 3) {
            return count;
        }

        for (int i = 1; i < movement.size() - 1; i++) {
            int[] position = movement.get(i);
            Piece piece = bord.arrangedBord.get(position[0]).get(position[1]);
            if (piece.superPrivilege || position[0] <= 2 || position[0] >= 9) {
                count += 2;
            } else {
                count += 1;
            }
        }
        return count;
    }

    private List<int[]> findBestAiMovement(Bord bord, String computerPlayer, String humanPlayer) throws Exception {
        List<List<int[]>> legalMovements = getSearchMovements(bord, computerPlayer, humanPlayer, true);
        if (legalMovements.isEmpty()) {
            return new ArrayList<>();
        }

        int bestScore = Integer.MIN_VALUE;
        List<int[]> bestMovement = legalMovements.get(0);
        SimulationState savedState = saveSimulationState(bord);

        for (List<int[]> movement : legalMovements) {
            try {
                int trapBonus = trapStrategyBonus(bord, movement, computerPlayer, humanPlayer);
                arrayMove(bord, computerPlayer, copyMovement(movement));
                int score = minimax(bord, difficulty.depth - 1, false, computerPlayer, humanPlayer, Integer.MIN_VALUE, Integer.MAX_VALUE);
                score += trapBonus;

                if (score > bestScore || (score == bestScore && isBetterTieBreak(movement, bestMovement, computerPlayer))) {
                    bestScore = score;
                    bestMovement = movement;
                }
            } catch (Exception ignored) {
                // Skip broken generated moves and continue searching valid options.
            } finally {
                restoreSimulationState(bord, savedState);
            }
        }

        return copyMovement(bestMovement);
    }

    private int minimax(Bord bord, int depth, boolean computerTurn, String computerPlayer, String humanPlayer, int alpha, int beta) throws Exception {
        if (depth == 0 || bord.getScore(computerPlayer) >= 30 || bord.getScore(humanPlayer) >= 30) {
            return evaluateBord(bord, computerPlayer, humanPlayer);
        }

        String attacker = computerTurn ? computerPlayer : humanPlayer;
        String victim = computerTurn ? humanPlayer : computerPlayer;
        List<List<int[]>> legalMovements = getSearchMovements(bord, attacker, victim, computerTurn);

        if (legalMovements.isEmpty()) {
            return computerTurn ? -WIN_SCORE : WIN_SCORE;
        }

        SimulationState savedState = saveSimulationState(bord);

        if (computerTurn) {
            int bestScore = Integer.MIN_VALUE;
            for (List<int[]> movement : legalMovements) {
                try {
                    arrayMove(bord, attacker, copyMovement(movement));
                    bestScore = Math.max(bestScore, minimax(bord, depth - 1, false, computerPlayer, humanPlayer, alpha, beta));
                    alpha = Math.max(alpha, bestScore);
                } catch (Exception ignored) {
                    bestScore = Math.max(bestScore, -INVALID_BRANCH_SCORE);
                } finally {
                    restoreSimulationState(bord, savedState);
                }
                if (beta <= alpha) {
                    break;
                }
            }
            return bestScore;
        } else {
            int bestScore = Integer.MAX_VALUE;
            for (List<int[]> movement : legalMovements) {
                try {
                    arrayMove(bord, attacker, copyMovement(movement));
                    bestScore = Math.min(bestScore, minimax(bord, depth - 1, true, computerPlayer, humanPlayer, alpha, beta));
                    beta = Math.min(beta, bestScore);
                } catch (Exception ignored) {
                    bestScore = Math.min(bestScore, INVALID_BRANCH_SCORE);
                } finally {
                    restoreSimulationState(bord, savedState);
                }
                if (beta <= alpha) {
                    break;
                }
            }
            return bestScore;
        }
    }

    private int evaluateBord(Bord bord, String computerPlayer, String humanPlayer) {
        int heuristicScore = heuristicEvaluation(bord, computerPlayer, humanPlayer);
        if (aiMode == AiMode.NEURAL_MINIMAX) {
            return heuristicScore + neuralEvaluationScore(bord, computerPlayer, humanPlayer, heuristicScore);
        }
        return heuristicScore;
    }

    public int heuristicEvaluation(Bord bord, String computerPlayer, String humanPlayer) {
        int score = 0;

        for (int row = 0; row < bord.arrangedBord.size(); row++) {
            for (int col = 0; col < bord.arrangedBord.get(row).size(); col++) {
                Piece piece = bord.arrangedBord.get(row).get(col);
                if (piece.team.equals("none")) {
                    continue;
                }

                int value = piece.superPrivilege ? 260 : 100;
                value += centerControlValue(row, col);
                value += edgeSafetyValue(row, col);

                if (piece.team.equals(computerPlayer)) {
                    value += promotionValue(row, piece, bord.player1, bord.player2);
                    score += value;
                } else if (piece.team.equals(humanPlayer)) {
                    value += promotionValue(row, piece, bord.player1, bord.player2);
                    score -= value;
                }
            }
        }

        score += getLegalMovements(bord, computerPlayer, humanPlayer).size() * 6;
        score -= getLegalMovements(bord, humanPlayer, computerPlayer).size() * 6;
        return score;
    }

    private int neuralEvaluationScore(Bord bord, String computerPlayer, String humanPlayer, int heuristicScore) {
        NeuralNetworkModel model = getNeuralModel();
        if (model == null || model.getGamesTrained() <= 0) {
            return 0;
        }

        String cacheKey = computerPlayer + "|" + humanPlayer + "|" + boardEncoder.encode(bord, computerPlayer);
        Integer cachedScore = neuralScoreCache.get(cacheKey);
        if (cachedScore != null) {
            return cachedScore;
        }

        double prediction = model.predict(boardFeatures.encode(bord, computerPlayer, humanPlayer));
        if (Math.abs(heuristicScore) > 80 && Math.signum(prediction) != Math.signum(heuristicScore)) {
            return 0;
        }

        int score = (int) Math.round(prediction * neuralEvaluationWeight);
        if (neuralScoreCache.size() > 100000) {
            neuralScoreCache.clear();
        }
        neuralScoreCache.put(cacheKey, score);
        return score;
    }

    private NeuralNetworkModel getNeuralModel() {
        if (!neuralEvaluationEnabled) {
            return null;
        }
        if (neuralModelLoadAttempted) {
            return neuralModel;
        }

        neuralModelLoadAttempted = true;
        for (Path path : neuralModelPaths()) {
            if (Files.exists(path)) {
                try {
                    neuralModel = NeuralNetworkModel.load(path);
                    if (logMovements) {
                        System.out.println("Loaded neural minimax evaluator: " + path.toAbsolutePath());
                    }
                    return neuralModel;
                } catch (IOException ignored) {
                    // Fall back to the original minimax heuristic if the model cannot be loaded.
                }
            }
        }
        return null;
    }

    private List<Path> neuralModelPaths() {
        return Arrays.asList(
            Paths.get("ai-training", "neural-model-fixed.json"),
            Paths.get("..", "ai-training", "neural-model-fixed.json"),
            Paths.get("ai-training", "neural-model.json"),
            Paths.get("..", "ai-training", "neural-model.json")
        );
    }

    private QLearningModel getQModel() {
        if (qModelLoadAttempted) {
            return qModel;
        }

        qModelLoadAttempted = true;
        for (Path path : qModelPaths()) {
            if (Files.exists(path)) {
                try {
                    qModel = QLearningModel.load(path);
                    qLearningPlayer = new QLearningPlayer(qModel, legalMoveProvider);
                    if (logMovements) {
                        System.out.println("Loaded Q-table model: " + path.toAbsolutePath());
                    }
                    return qModel;
                } catch (IOException ignored) {
                    // Fall back to minimax if Q-table data cannot be loaded.
                }
            }
        }
        return null;
    }

    private List<Path> qModelPaths() {
        return Arrays.asList(
            Paths.get("ai-training", "q-values.json"),
            Paths.get("..", "ai-training", "q-values.json")
        );
    }

    private int promotionValue(int row, Piece piece, String player1, String player2) {
        if (piece.superPrivilege) {
            return 0;
        }
        if (piece.team.equals(player1)) {
            return row * 8;
        }
        if (piece.team.equals(player2)) {
            return (11 - row) * 8;
        }
        return 0;
    }

    private int centerControlValue(int row, int col) {
        int rowDistance = Math.abs(row - 5);
        int colDistance = Math.abs(col - 5);
        return Math.max(0, 16 - rowDistance - colDistance);
    }

    private int edgeSafetyValue(int row, int col) {
        return (row == 0 || row == 11 || col == 0 || col == 11) ? 12 : 0;
    }

    private boolean isBetterTieBreak(List<int[]> candidate, List<int[]> currentBest, String computerPlayer) {
        if (candidate.size() != currentBest.size()) {
            return candidate.size() > currentBest.size();
        }
        int[] candidateEnd = candidate.get(candidate.size() - 1);
        int[] currentEnd = currentBest.get(currentBest.size() - 1);
        if (computerPlayer.equals("Computer")) {
            return candidateEnd[0] > currentEnd[0];
        }
        return candidateEnd[0] < currentEnd[0];
    }

    private String movementText(List<int[]> movement) {
        return movement.stream()
            .map(position -> position[0] + "," + position[1])
            .collect(Collectors.joining(" -> "));
    }

    private List<int[]> findQTableMovement(Bord bord, String player1, String player2) throws Exception {
        if (getQModel() == null || qLearningPlayer == null) {
            return findBestAiMovement(bord, player1, player2);
        }

        QLearningPlayer.Decision decision = qLearningPlayer.chooseMove(bord, player1, player2, false);
        if (decision == null || decision.movement.isEmpty()) {
            return new ArrayList<>();
        }
        return copyMovement(decision.movement);
    }

    private List<int[]> findNeuralMovement(Bord bord, String player1, String player2) throws Exception {
        NeuralNetworkModel model = getNeuralModel();
        if (model == null || model.getGamesTrained() <= 0) {
            return findBestAiMovement(bord, player1, player2);
        }

        List<List<int[]>> legalMovements = legalMoveProvider.getLegalMoves(bord, player1, player2);
        if (legalMovements.isEmpty()) {
            return new ArrayList<>();
        }

        double bestScore = Double.NEGATIVE_INFINITY;
        List<int[]> bestMovement = legalMovements.get(0);
        SimulationState savedState = saveSimulationState(bord);

        for (List<int[]> movement : legalMovements) {
            try {
                double tacticalScore = quickMovementScore(bord, movement, player1, player2, true) * 0.001;
                double trapScore = trapStrategyBonus(bord, movement, player1, player2) * 0.004;
                arrayMove(bord, player1, copyMovement(movement));
                double score = model.predict(boardFeatures.encode(bord, player1, player2));
                score += tacticalScore + trapScore;
                if (score > bestScore) {
                    bestScore = score;
                    bestMovement = movement;
                }
            } catch (Exception ignored) {
                // Skip invalid generated moves.
            } finally {
                restoreSimulationState(bord, savedState);
            }
        }

        return copyMovement(bestMovement);
    }

    public List<int[]> play(Bord bord,String player1,String player2) throws Exception{
        List<int[]> bestOne;
        if (aiMode == AiMode.Q_TABLE) {
            bestOne = findQTableMovement(bord, player1, player2);
        } else if (aiMode == AiMode.NEURAL) {
            bestOne = findNeuralMovement(bord, player1, player2);
        } else {
            bestOne = findBestAiMovement(bord, player1, player2);
        }
        if (bestOne.isEmpty()) {
            throw new WrongMovement("Computer has no legal movement");
        }
        if (logMovements) {
            System.out.println("AI mode = " + aiMode.getLabel());
            System.out.println("AI movement = "+movementText(bestOne));
        }
        lastTrapScore = trapStrategyBonus(bord, bestOne, player1, player2);
        arrayMove(bord,player1,copyMovement(bestOne));
        lastMovementIsTrap = lastTrapScore > 0;
        return bestOne;

    }


}
