package com.pulsemonitor.client.viewmodel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The last 60 values of one or more lines of a live graph. */
public final class GraphModel {

    public static final int POINTS = 60;

    private final double[][] values;
    private final List<Runnable> listeners = new ArrayList<>();

    public GraphModel(int lines) {
        this.values = new double[lines][POINTS];
    }

    /** Adds one value per line. Everything moves one step to the left. */
    public void push(double... newest) {
        for (int line = 0; line < values.length; line++) {
            System.arraycopy(values[line], 1, values[line], 0, POINTS - 1);
            values[line][POINTS - 1] = newest[line];
        }
        listeners.forEach(Runnable::run);
    }

    public void clear() {
        for (double[] line : values) {
            Arrays.fill(line, 0);
        }
        listeners.forEach(Runnable::run);
    }

    public int lines() {
        return values.length;
    }

    public double get(int line, int point) {
        return values[line][point];
    }

    public double max() {
        return Arrays.stream(values).flatMapToDouble(Arrays::stream).max().orElse(0);
    }

    // Pattern: Observer - the chart redraws itself when the model changes.
    public void onChange(Runnable listener) {
        listeners.add(listener);
    }
}
