package snowride;

import snowride.controller.ConsoleController;
import snowride.io.DomainLoader;
import snowride.view.ConsoleView;

/** Point d’entrée de SnowRide en mode console. */
public final class Main {
    public static void main(String[] args) {
        new ConsoleController(new ConsoleView(System.in, System.out), new DomainLoader()).run();
    }
}
