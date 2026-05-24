package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.PlayBord;
import com.janith.checkersgame.Tools;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class LegalMoveProvider {
    private final PlayBord playBord = new PlayBord();

    public List<List<int[]>> getLegalMoves(Bord bord, String attacker, String victim) {
        Tools tools = new Tools();
        List<List<int[]>> captures = tools.collectAllCapture(
            bord,
            tools.findCapturePieces(bord, attacker, victim),
            attacker,
            victim
        );
        if (!captures.isEmpty()) {
            return copyMovements(captures);
        }
        return copyMovements(tools.scanMoveablePieces(bord, attacker));
    }

    public void applyMove(Bord bord, String player, List<int[]> movement) throws Exception {
        playBord.arrayMove(bord, player, copyMovement(movement));
    }

    public List<int[]> copyMovement(List<int[]> movement) {
        return movement.stream()
            .map(position -> Arrays.copyOf(position, position.length))
            .collect(Collectors.toList());
    }

    private List<List<int[]>> copyMovements(List<List<int[]>> movements) {
        List<List<int[]>> copies = new ArrayList<>();
        for (List<int[]> movement : movements) {
            copies.add(copyMovement(movement));
        }
        return copies;
    }
}
