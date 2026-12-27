package org.oristool.rospino;

import org.jfree.chart.ChartUtils;
import org.oristool.models.stpn.TransientSolution;
import org.oristool.models.stpn.TransientSolutionViewer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class CompletionCdf {

    private static final double PLATEAU_TOLERANCE = 1e-8;

    private CompletionCdf() {
    }

    /** Saves the sampled CDF, shortening the final plateau when it spans more than two steps. */
    public static void writePng(TransientSolution<?, ?> solution, String scenario, Path output)
            throws IOException {
        if (solution.getColumnStates().size() != 1) {
            throw new IllegalArgumentException("La soluzione deve avere una sola colonna di completamento");
        }

        var chart = TransientSolutionViewer.solutionChart(solution).getChart();
        chart.setTitle("CDF del tempo di completamento\n" + scenario);
        chart.removeLegend();
        var plot = chart.getXYPlot();
        plot.getDomainAxis().setLabel("Tempo t");
        plot.getDomainAxis().setVerticalTickLabels(false);
        plot.getDomainAxis().setAutoRange(true);
        plot.getRangeAxis().setLabel("P(T ≤ t)");
        plot.getRangeAxis().setRange(-0.02, 1.02);

        var samples = plot.getDataset();
        int last = samples.getItemCount(0) - 1;
        int plateauStart = last;
        double finalProbability = samples.getYValue(0, last);
        while (plateauStart > 0 && Math.abs(samples.getYValue(0, plateauStart - 1) - finalProbability)
                <= PLATEAU_TOLERANCE) {
            plateauStart--;
        }
        if (last > 0) {
            int visibleLast = Math.min(last, plateauStart + 2);
            plot.getDomainAxis().setRange(0.0, samples.getXValue(0, visibleLast));
        }

        Files.createDirectories(output.toAbsolutePath().getParent());
        ChartUtils.saveChartAsPNG(output.toFile(), chart, 1000, 560);
    }
}
