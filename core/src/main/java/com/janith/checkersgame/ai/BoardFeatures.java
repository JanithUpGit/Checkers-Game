package com.janith.checkersgame.ai;

public class BoardFeatures {
    public double material;
    public double kings;
    public double mobility;
    public double captures;
    public double center;
    public double promotion;
    public double attack;
    public double safety;

    public double[] toArray() {
        return new double[] {
            material,
            kings,
            mobility,
            captures,
            center,
            promotion,
            attack,
            safety
        };
    }
}
