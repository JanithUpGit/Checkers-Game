package com.janith.checkersgame.ai;

import java.util.List;
import java.util.stream.Collectors;

public class MoveEncoder {
    public String encode(List<int[]> movement) {
        return movement.stream()
            .map(position -> position[0] + "," + position[1])
            .collect(Collectors.joining("->"));
    }
}
