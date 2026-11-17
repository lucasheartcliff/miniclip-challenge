package com.lucasheartcliff.detask.sparkstreaming;

/** Entry point of the spark-streaming component: minute aggregations over events.clean. Not implemented yet. */
public final class SparkStreamingApp {

    private SparkStreamingApp() {
    }

    /** Returns a one-line description of what this component does. */
    public static String description() {
        return "spark-streaming: minute aggregations over events.clean";
    }

    /** Starts the component. */
    public static void main(String[] args) {
        System.out.println(description());
    }
}
