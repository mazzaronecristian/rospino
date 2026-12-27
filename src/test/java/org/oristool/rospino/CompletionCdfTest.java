package org.oristool.rospino;

import org.junit.jupiter.api.Test;
import org.oristool.models.stpn.TransientSolution;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.oristool.rospino.CompletionCdf.Dominance.*;

class CompletionCdfTest {
    @Test
    void higherCdfDominatesForCompletionTimes() {
        var first = cdf("1.0", 0.6, 0.8);
        var second = cdf("1", 0.3, 0.8000005);

        assertEquals(FIRST_DOMINATES, CompletionCdf.compare(first, second, 1e-6));
        assertEquals(SECOND_DOMINATES, CompletionCdf.compare(second, first, 1e-6));
        assertEquals(INCOMPARABLE, CompletionCdf.compare(first, second, 0));
    }

    @Test
    void differencesWithinToleranceAreEquivalent() {
        var first = cdf("1", 0.4, 0.7);
        var second = cdf("1", 0.4000005, 0.6999995);

        assertEquals(EQUIVALENT, CompletionCdf.compare(first, second, 1e-6));
    }

    @Test
    void rejectsDifferentTimeGrids() {
        var first = cdf("1", 0.4, 0.7);
        var second = cdf("2", 0.4, 0.7);

        assertThrows(IllegalArgumentException.class, () -> CompletionCdf.compare(first, second, 1e-6));
    }

    private static TransientSolution<String, String> cdf(String step, double atFirstStep, double atSecondStep) {
        var tick = new BigDecimal(step);
        var solution = new TransientSolution<>(tick.multiply(BigDecimal.valueOf(3)), tick,
                List.of("other", "initial"), List.of("completed"), "initial");
        solution.getSolution()[1][1][0] = atFirstStep;
        solution.getSolution()[2][1][0] = atSecondStep;
        solution.getSolution()[3][1][0] = 1;
        return solution;
    }
}
