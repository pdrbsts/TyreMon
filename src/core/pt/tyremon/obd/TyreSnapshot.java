package pt.tyremon.obd;

/** Leitura dos pneus. Índices FL..SPARE; null = valor inválido ou inexistente. */
public final class TyreSnapshot {
    public static final int FL = 0, FR = 1, RL = 2, RR = 3, SPARE = 4;

    public final Double[] pressureBar;
    public final Integer[] tempC;

    public TyreSnapshot(Double[] pressureBar, Integer[] tempC) {
        this.pressureBar = pressureBar;
        this.tempC = tempC;
    }
}
