package com.janith.checkersgame;

import com.janith.checkersgame.ai.LinearBoardEvaluator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

public class Computer extends Tools{
    private static final int WIN_SCORE = 100000;
    private static final int INVALID_BRANCH_SCORE = 50000;
    private static final int TRAP_NET_WEIGHT = 55;
    private static final int TRAP_SCORE_CAP = 180;
    private static final int TRAP_CAPTURE_SEARCH_LIMIT = 8;
    private static final int DEFAULT_EXPLORATION_TOP_MOVES = 4;
    private static final int SUPER_STRATEGY_SCORE_CAP = 260;
    private static final int MIN_TRAP_RESPONSE_GAIN = 1;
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
    int captureTopRate;
    int trapTopRate;
    boolean captureFind ;
    public String saveBordJsonForFreeMovement;
    Police newpolice = new Police();
    private final LinearBoardEvaluator trainedEvaluator = new LinearBoardEvaluator();
    private String lastDecisionLog = "";
    private boolean decisionLoggingEnabled = true;
    private boolean trainedEvaluatorEnabled = true;
    private double explorationRate = 0.0;
    private int explorationTopMoves = DEFAULT_EXPLORATION_TOP_MOVES;
    private final Random random = new Random();
    private TrapPlan pendingTrapPlan;
    private List<int[]> activatedTrapResponse = new ArrayList<>();

    public boolean lastMovementIsTrap = false;

    private static class SimulationState {
        String bordJson;
        int[] lastMovementEndPosition;
        int[] lastMovementPiecePosition;
        String lastMovementDid;
        boolean lastMovementIsCapture;
        List<int[]> lastDeletedPieces;
    }

    private static class ScoredMovement {
        List<int[]> movement;
        int score;

        ScoredMovement(List<int[]> movement, int score) {
            this.movement = movement;
            this.score = score;
        }
    }

    private static class TrapPlan {
        List<int[]> expectedHumanMovement;
        List<int[]> responseMovement;
        int netGain;

        TrapPlan(List<int[]> expectedHumanMovement, List<int[]> responseMovement, int netGain) {
            this.expectedHumanMovement = expectedHumanMovement;
            this.responseMovement = responseMovement;
            this.netGain = netGain;
        }
    }

    public void setDifficulty(AiDifficulty difficulty) {
        if (difficulty != null) {
            this.difficulty = difficulty;
        }
    }

    public void setDecisionLoggingEnabled(boolean decisionLoggingEnabled) {
        this.decisionLoggingEnabled = decisionLoggingEnabled;
    }

    public void setTrainedEvaluatorEnabled(boolean trainedEvaluatorEnabled) {
        this.trainedEvaluatorEnabled = trainedEvaluatorEnabled;
    }

    public void setExploration(double explorationRate, int explorationTopMoves) {
        this.explorationRate = Math.max(0.0, Math.min(1.0, explorationRate));
        this.explorationTopMoves = Math.max(1, explorationTopMoves);
    }

    public void observePlayerMovement(List<int[]> movement) {
        if (pendingTrapPlan != null && sameMovement(movement, pendingTrapPlan.expectedHumanMovement)) {
            activatedTrapResponse = copyMovement(pendingTrapPlan.responseMovement);
        } else {
            activatedTrapResponse = new ArrayList<>();
        }
        pendingTrapPlan = null;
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

    private List<List<int[]>> getSearchMovements(Bord bord, String attacker, String victim) {
        Tools tools = new Tools();
        List<List<int[]>> captures = tools.collectAllCapture(
            bord,
            tools.findCapturePieces(bord, attacker, victim),
            attacker,
            victim
        );
        List<List<int[]>> movements = new ArrayList<>(captures);

        if (!captures.isEmpty()) {
            movements.addAll(tools.scanMoveablePieces(bord, attacker));
            return movements;
        }
        return tools.scanMoveablePieces(bord, attacker);
    }

    private List<List<int[]>> getSearchMovements(Bord bord, String attacker, String victim, boolean maximizing) {
        List<List<int[]>> legalMovements = new ArrayList<>(getSearchMovements(bord, attacker, victim));
        boolean hasMandatoryCapture = !getMandatoryCaptures(bord, attacker, victim).isEmpty();
        legalMovements.sort((first, second) -> Integer.compare(
            quickMovementScore(bord, second, attacker, victim, maximizing),
            quickMovementScore(bord, first, attacker, victim, maximizing)
        ));

        if (!hasMandatoryCapture && legalMovements.size() > difficulty.maxMoves) {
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

    private boolean sameMovement(List<int[]> first, List<int[]> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            if (!Arrays.equals(first.get(i), second.get(i))) {
                return false;
            }
        }
        return true;
    }

    private boolean isMandatoryCaptureMovement(List<int[]> movement, List<List<int[]>> mandatoryCaptures) {
        for (List<int[]> capture : mandatoryCaptures) {
            if (sameMovement(movement, capture)) {
                return true;
            }
        }
        return false;
    }

    private String formatMovement(Bord bord, List<int[]> movement) {
        List<String> positions = new ArrayList<>();
        for (int[] position : movement) {
            positions.add(bord.bordPosition.get(position[0]).get(position[1]));
        }
        return String.join(" -> ", positions);
    }

    private String buildDecisionLog(Bord bord, List<int[]> movement, int score, List<List<int[]>> mandatoryCaptures) {
        boolean captureAvailable = !mandatoryCaptures.isEmpty();
        boolean selectedCapture = isMandatoryCaptureMovement(movement, mandatoryCaptures);
        String movementType = selectedCapture ? "capture" : "normal move";
        String reason;

        if (captureAvailable && selectedCapture) {
            reason = "capture selected because minimax score " + score + " is better than skipping capture";
        } else if (captureAvailable) {
            reason = "capture skipped because losing the missed-capture piece is better than the capture line, minimax score " + score;
        } else {
            reason = "no capture available, best positional move by minimax score " + score;
        }
        return "decision : " + movementType + " " + formatMovement(bord, movement) + " | reason : " + reason;
    }

    private List<List<int[]>> getMandatoryCaptures(Bord bord, String attacker, String victim) {
        Tools tools = new Tools();
        return tools.collectAllCapture(
            bord,
            tools.findCapturePieces(bord, attacker, victim),
            attacker,
            victim
        );
    }

    private void applyMissedCapturePenalty(Bord bord, List<List<int[]>> mandatoryCaptures) {
        if (mandatoryCaptures.isEmpty() || bord.lastMovementIsCapture) {
            return;
        }

        List<int[]> bestCapture = findMaxLenList(mandatoryCaptures, bord);
        int[] piecePosition = bestCapture.get(0);
        if (bord.arrangedBord.get(piecePosition[0]).get(piecePosition[1]).toString().equals("Empty")) {
            piecePosition = bord.lastMovementEndPosition;
        }
        bord.arrangedBord.get(piecePosition[0]).set(piecePosition[1], new EmptyPiece());
    }

    private void applySearchMovement(Bord bord, String attacker, String victim, List<int[]> movement) throws Exception {
        List<List<int[]>> mandatoryCaptures = getMandatoryCaptures(bord, attacker, victim);
        arrayMove(bord, attacker, copyMovement(movement));
        applyMissedCapturePenalty(bord, mandatoryCaptures);
    }

    private List<int[]> findBestAiMovement(Bord bord, String computerPlayer, String humanPlayer) throws Exception {
        List<List<int[]>> legalMovements = getSearchMovements(bord, computerPlayer, humanPlayer, true);
        if (legalMovements.isEmpty()) {
            return new ArrayList<>();
        }

        int bestScore = Integer.MIN_VALUE;
        List<int[]> bestMovement = legalMovements.get(0);
        List<ScoredMovement> scoredMovements = new ArrayList<>();
        List<List<int[]>> mandatoryCaptures = getMandatoryCaptures(bord, computerPlayer, humanPlayer);
        SimulationState savedState = saveSimulationState(bord);

        for (List<int[]> movement : legalMovements) {
            try {
                applySearchMovement(bord, computerPlayer, humanPlayer, movement);
                int score = minimax(bord, difficulty.depth - 1, false, computerPlayer, humanPlayer, Integer.MIN_VALUE, Integer.MAX_VALUE);
                scoredMovements.add(new ScoredMovement(movement, score));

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

        if (explorationRate > 0 && scoredMovements.size() > 1 && random.nextDouble() < explorationRate) {
            scoredMovements.sort((first, second) -> Integer.compare(second.score, first.score));
            int limit = Math.min(explorationTopMoves, scoredMovements.size());
            ScoredMovement explored = scoredMovements.get(random.nextInt(limit));
            bestMovement = explored.movement;
            bestScore = explored.score;
        }

        lastDecisionLog = buildDecisionLog(bord, bestMovement, bestScore, mandatoryCaptures);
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
                    applySearchMovement(bord, attacker, victim, movement);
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
                    applySearchMovement(bord, attacker, victim, movement);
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
        score += superPieceStrategyScore(bord, computerPlayer, humanPlayer);
        score -= superPieceStrategyScore(bord, humanPlayer, computerPlayer);
        score += trapPotentialScore(bord, computerPlayer, humanPlayer);
        score -= trapPotentialScore(bord, humanPlayer, computerPlayer);
        if (trainedEvaluatorEnabled) {
            score += trainedEvaluator.evaluate(bord, computerPlayer, humanPlayer);
        }
        return score;
    }

    private int superPieceStrategyScore(Bord bord, String owner, String opponent) {
        int score = 0;
        List<int[]> endangeredSuperPieces = endangeredSuperPieces(bord, owner, opponent);

        for (int row = 0; row < bord.arrangedBord.size(); row++) {
            for (int col = 0; col < bord.arrangedBord.get(row).size(); col++) {
                Piece piece = bord.arrangedBord.get(row).get(col);
                if (!piece.team.equals(owner) || !piece.superPrivilege) {
                    continue;
                }

                int[] position = new int[] {row, col};
                if (containsPosition(endangeredSuperPieces, position)) {
                    score -= 180;
                }

                score += superEscapeValue(bord, row, col);
                score += superSupportValue(bord, row, col, owner);
                score += superPressureValue(bord, row, col, opponent);
                score += centerControlValue(row, col) * 2;
                if (isEdge(row, col)) {
                    score += 18;
                }
            }
        }

        return Math.max(-SUPER_STRATEGY_SCORE_CAP, Math.min(SUPER_STRATEGY_SCORE_CAP, score));
    }

    private List<int[]> endangeredSuperPieces(Bord bord, String owner, String opponent) {
        List<int[]> endangered = new ArrayList<>();
        for (List<int[]> capture : getMandatoryCaptures(bord, opponent, owner)) {
            for (int i = 1; i < capture.size(); i++) {
                int[] position = capture.get(i);
                Piece piece = bord.arrangedBord.get(position[0]).get(position[1]);
                if (piece.team.equals(owner) && piece.superPrivilege) {
                    endangered.add(Arrays.copyOf(position, position.length));
                }
            }
        }
        return endangered;
    }

    private int superEscapeValue(Bord bord, int row, int col) {
        int openDirections = 0;
        int[][] directions = new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] direction : directions) {
            int nextRow = row + direction[0];
            int nextCol = col + direction[1];
            if (isInsideBord(nextRow, nextCol)
                && bord.arrangedBord.get(nextRow).get(nextCol).toString().equals("Empty")) {
                openDirections++;
            }
        }
        return openDirections * 16;
    }

    private int superSupportValue(Bord bord, int row, int col, String owner) {
        int support = 0;
        int[][] directions = new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] direction : directions) {
            int nextRow = row + direction[0];
            int nextCol = col + direction[1];
            if (isInsideBord(nextRow, nextCol)
                && bord.arrangedBord.get(nextRow).get(nextCol).team.equals(owner)) {
                support += 14;
            }
        }
        return support;
    }

    private int superPressureValue(Bord bord, int row, int col, String opponent) {
        int pressure = 0;
        int[][] directions = new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] direction : directions) {
            int nextRow = row + direction[0];
            int nextCol = col + direction[1];
            for (int distance = 1; isInsideBord(nextRow, nextCol) && distance <= 4; distance++) {
                Piece piece = bord.arrangedBord.get(nextRow).get(nextCol);
                if (!piece.team.equals("none")) {
                    if (piece.team.equals(opponent)) {
                        pressure += Math.max(4, 18 - distance * 3);
                    }
                    break;
                }
                nextRow += direction[0];
                nextCol += direction[1];
            }
        }
        return pressure;
    }

    private int trapPotentialScore(Bord bord, String trapper, String opponent) {
        Tools tools = new Tools();
        List<List<int[]>> opponentCaptures = tools.collectAllCapture(
            bord,
            tools.findCapturePieces(bord, opponent, trapper),
            opponent,
            trapper
        );

        if (opponentCaptures.isEmpty()) {
            return 0;
        }

        int worstNetGain = Integer.MAX_VALUE;
        int checkedCaptures = 0;
        SimulationState savedState = saveSimulationState(bord);

        for (List<int[]> opponentCapture : opponentCaptures) {
            if (checkedCaptures >= TRAP_CAPTURE_SEARCH_LIMIT) {
                break;
            }
            checkedCaptures++;

            try {
                int opponentGain = Math.max(0, captureValueCount(bord, opponentCapture) - 1);
                arrayMove(bord, opponent, copyMovement(opponentCapture));

                List<List<int[]>> counterCaptures = tools.collectAllCapture(
                    bord,
                    tools.findCapturePieces(bord, trapper, opponent),
                    trapper,
                    opponent
                );
                List<int[]> bestCounterCapture = findMaxLenList(counterCaptures, bord);
                int counterGain = Math.max(0, captureValueCount(bord, bestCounterCapture) - 1);

                worstNetGain = Math.min(worstNetGain, counterGain - opponentGain);
            } catch (Exception ignored) {
                // A generated trap line can be stale after simulation; ignore it and keep evaluation stable.
            } finally {
                restoreSimulationState(bord, savedState);
            }
        }

        if (worstNetGain <= 0 || worstNetGain == Integer.MAX_VALUE) {
            return 0;
        }
        return Math.min(TRAP_SCORE_CAP, worstNetGain * TRAP_NET_WEIGHT);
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

    private boolean isEdge(int row, int col) {
        return row == 0 || row == 11 || col == 0 || col == 11;
    }

    private boolean isInsideBord(int row, int col) {
        return row >= 0 && row < 12 && col >= 0 && col < 12;
    }

    private boolean containsPosition(List<int[]> positions, int[] target) {
        for (int[] position : positions) {
            if (Arrays.equals(position, target)) {
                return true;
            }
        }
        return false;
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

    private List<int[]> getActivatedTrapResponse(Bord bord, String computerPlayer, String humanPlayer) {
        if (activatedTrapResponse.isEmpty()) {
            return new ArrayList<>();
        }

        for (List<int[]> movement : getMandatoryCaptures(bord, computerPlayer, humanPlayer)) {
            if (sameMovement(movement, activatedTrapResponse)) {
                return copyMovement(activatedTrapResponse);
            }
        }

        activatedTrapResponse = new ArrayList<>();
        return new ArrayList<>();
    }

    private void rememberTrapPlan(Bord bord, String computerPlayer, String humanPlayer) {
        pendingTrapPlan = null;
        List<List<int[]>> humanCaptures = getMandatoryCaptures(bord, humanPlayer, computerPlayer);
        if (humanCaptures.isEmpty()) {
            return;
        }

        TrapPlan bestPlan = null;
        SimulationState savedState = saveSimulationState(bord);

        for (List<int[]> humanCapture : humanCaptures) {
            try {
                int humanGain = Math.max(0, captureValueCount(bord, humanCapture) - 1);
                applySearchMovement(bord, humanPlayer, computerPlayer, humanCapture);

                List<List<int[]>> counterCaptures = getMandatoryCaptures(bord, computerPlayer, humanPlayer);
                List<int[]> response = findMaxLenList(counterCaptures, bord);
                if (response.isEmpty()) {
                    continue;
                }

                int counterGain = Math.max(0, captureValueCount(bord, response) - 1);
                int netGain = counterGain - humanGain;
                if (netGain >= MIN_TRAP_RESPONSE_GAIN && (bestPlan == null || netGain > bestPlan.netGain)) {
                    bestPlan = new TrapPlan(copyMovement(humanCapture), copyMovement(response), netGain);
                }
            } catch (Exception ignored) {
                // Trap memory is an optional tactical hint; invalid simulations should not affect normal AI.
            } finally {
                restoreSimulationState(bord, savedState);
            }
        }

        pendingTrapPlan = bestPlan;
    }

    public List<int[]> play(Bord bord,String player1,String player2) throws Exception{
        List<int[]> bestOne = getActivatedTrapResponse(bord, player1, player2);
        boolean usedTrapMemory = !bestOne.isEmpty();
        if (!usedTrapMemory) {
            bestOne = findBestAiMovement(bord, player1, player2);
        }
        if (bestOne.isEmpty()) {
            throw new WrongMovement("Computer has no legal movement");
        }
        if (decisionLoggingEnabled) {
            if (usedTrapMemory) {
                lastDecisionLog = "decision : trap response " + formatMovement(bord, bestOne)
                    + " | reason : player followed saved trap line";
            }
            System.out.println(lastDecisionLog);
        }
        arrayMove(bord,player1,copyMovement(bestOne));
        activatedTrapResponse = new ArrayList<>();
        rememberTrapPlan(bord, player1, player2);
        lastMovementIsTrap = false;
        return bestOne;

    }


}
