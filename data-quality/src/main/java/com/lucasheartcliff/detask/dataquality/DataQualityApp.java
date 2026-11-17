package com.lucasheartcliff.detask.dataquality;

/** Entry point of the data-quality component: applies data quality rules from events.raw to events.clean. Not implemented yet. */
public final class DataQualityApp {

    private DataQualityApp() {
    }

    /** Returns a one-line description of what this component does. */
    public static String description() {
        return "data-quality: applies data quality rules from events.raw to events.clean";
    }

    /** Starts the component. */
    public static void main(String[] args) {
        System.out.println(description());
    }
}
