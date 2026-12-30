package dev.qixils.fahare.core.port;

/** Runs work on the main thread of the server. */
public interface TaskScheduler {

    Task runLater(int ticks, Runnable action);

    @FunctionalInterface
    interface Task {
        void cancel();
    }
}
