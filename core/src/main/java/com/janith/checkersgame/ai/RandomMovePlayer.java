package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;

import java.util.List;
import java.util.Random;

public class RandomMovePlayer {
    private final LegalMoveProvider moveProvider;
    private final Random random = new Random();

    public RandomMovePlayer(LegalMoveProvider moveProvider) {
        this.moveProvider = moveProvider;
    }

    public List<int[]> chooseMove(Bord bord, String player, String opponent) {
        List<List<int[]>> legalMoves = moveProvider.getLegalMoves(bord, player, opponent);
        if (legalMoves.isEmpty()) {
            return null;
        }
        return moveProvider.copyMovement(legalMoves.get(random.nextInt(legalMoves.size())));
    }
}
