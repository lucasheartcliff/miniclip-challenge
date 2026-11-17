package com.lucasheartcliff.detask.sparkbatch;

/** Entry point of the spark-batch component: daily distinct users by country and platform. Not implemented yet. */
public final class SparkBatchApp {

    private SparkBatchApp() {
    }

    /** Returns a one-line description of what this component does. */
    public static String description() {
        return "spark-batch: daily distinct users by country and platform";
    }

    /** Starts the component. */
    public static void main(String[] args) {
        System.out.println(description());
    }
}
