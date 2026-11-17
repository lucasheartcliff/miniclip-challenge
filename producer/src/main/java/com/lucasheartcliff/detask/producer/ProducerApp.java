package com.lucasheartcliff.detask.producer;

/** Entry point of the producer component: sends init, match and in-app-purchase events to Kafka. Not implemented yet. */
public final class ProducerApp {

    private ProducerApp() {
    }

    /** Returns a one-line description of what this component does. */
    public static String description() {
        return "producer: sends init, match and in-app-purchase events to Kafka";
    }

    /** Starts the component. */
    public static void main(String[] args) {
        System.out.println(description());
    }
}
