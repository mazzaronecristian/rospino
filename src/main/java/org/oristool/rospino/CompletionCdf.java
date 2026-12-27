package org.oristool.rospino;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartUtils;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.chart.plot.SeriesRenderingOrder;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.oristool.models.stpn.TransientSolution;

import java.awt.BasicStroke;
import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class CompletionCdf {

    private static final double PLATEAU_TOLERANCE = 1e-8;

    private CompletionCdf() {
    }

    public enum Dominance {
        FIRST_DOMINATES,
        SECOND_DOMINATES,
        EQUIVALENT,
        INCOMPARABLE
    }

    /**
     * Compares completion CDFs at every sample of their common time grid.
     * Shorter completion times are better: the dominating CDF is higher by more
     * than the absolute tolerance at some sample and never lower beyond that tolerance.
     */
    public static Dominance compare(TransientSolution<?, ?> first, TransientSolution<?, ?> second,
            double tolerance) {
        if (!Double.isFinite(tolerance) || tolerance < 0) {
            throw new IllegalArgumentException("La tolleranza deve essere finita e non negativa");
        }
        int samples = first.getSamplesNumber();
        if (samples == 0 || samples != second.getSamplesNumber()
                || first.getStep().compareTo(second.getStep()) != 0) {
            throw new IllegalArgumentException("Le CDF devono avere la stessa griglia temporale");
        }

        int firstInitial = completionIndex(first);
        int secondInitial = completionIndex(second);
        double[][][] firstValues = first.getSolution();
        double[][][] secondValues = second.getSolution();
        boolean firstHigher = false;
        boolean secondHigher = false;
        for (int i = 0; i < samples; i++) {
            double firstProbability = firstValues[i][firstInitial][0];
            double secondProbability = secondValues[i][secondInitial][0];
            if (!Double.isFinite(firstProbability) || !Double.isFinite(secondProbability)) {
                throw new IllegalArgumentException("Probabilità non finita al campione " + i);
            }
            double difference = firstProbability - secondProbability;
            firstHigher |= difference > tolerance;
            secondHigher |= difference < -tolerance;
        }
        if (firstHigher && secondHigher) {
            return Dominance.INCOMPARABLE;
        }
        if (firstHigher) {
            return Dominance.FIRST_DOMINATES;
        }
        if (secondHigher) {
            return Dominance.SECOND_DOMINATES;
        }
        return Dominance.EQUIVALENT;
    }

    private static int completionIndex(TransientSolution<?, ?> solution) {
        if (solution.getColumnStates().size() != 1) {
            throw new IllegalArgumentException("La soluzione deve avere una sola colonna di completamento");
        }
        int initial = solution.getRegenerations().indexOf(solution.getInitialRegeneration());
        if (initial < 0) {
            throw new IllegalArgumentException("Rigenerazione iniziale assente");
        }
        return initial;
    }

    /** Saves the sampled CDF, shortening the final plateau when it spans more than two steps. */
    public static void writePng(TransientSolution<?, ?> solution, String scenario, Path output)
            throws IOException {
        var samples = new XYSeriesCollection(completionSeries(solution, scenario));
        writeChart(samples, "CDF del tempo di completamento\n" + scenario, output);
    }

    /** Saves two CDFs on the same axes, with a legend identifying their placements. */
    public static void writeComparisonPng(TransientSolution<?, ?> first, String firstLabel,
            TransientSolution<?, ?> second, String secondLabel, String scenario, Path output)
            throws IOException {
        var samples = new XYSeriesCollection(completionSeries(first, firstLabel));
        samples.addSeries(completionSeries(second, secondLabel));
        writeChart(samples, "Confronto delle CDF del tempo di completamento\n" + scenario, output);
    }

    private static XYSeries completionSeries(TransientSolution<?, ?> solution, String label) {
        int initial = completionIndex(solution);
        var series = new XYSeries(label);
        double step = solution.getStep().doubleValue();
        double[][][] values = solution.getSolution();
        for (int i = 0; i < solution.getSamplesNumber(); i++) {
            series.add(i * step, values[i][initial][0]);
        }
        return series;
    }

    private static void writeChart(XYSeriesCollection samples, String title, Path output) throws IOException {
        boolean comparison = samples.getSeriesCount() > 1;
        var chart = ChartFactory.createXYLineChart(title, "Tempo t", "P(T ≤ t)", samples,
                PlotOrientation.VERTICAL, comparison, false, false);
        var plot = chart.getXYPlot();
        plot.setBackgroundPaint(Color.WHITE);
        plot.setDomainGridlinesVisible(true);
        plot.setDomainGridlinePaint(Color.LIGHT_GRAY);
        plot.setRangeGridlinesVisible(true);
        plot.setRangeGridlinePaint(Color.LIGHT_GRAY);
        plot.getRangeAxis().setRange(-0.02, 1.02);
        if (comparison) {
            plot.setSeriesRenderingOrder(SeriesRenderingOrder.FORWARD);
            plot.getRenderer().setSeriesStroke(0, new BasicStroke(2.5f));
            plot.getRenderer().setSeriesStroke(1, new BasicStroke(2.5f, BasicStroke.CAP_BUTT,
                    BasicStroke.JOIN_ROUND, 10.0f, new float[]{7.0f, 5.0f}, 0.0f));
        }

        double visibleEnd = 0.0;
        for (int series = 0; series < samples.getSeriesCount(); series++) {
            int last = samples.getItemCount(series) - 1;
            if (last > 0) {
                int plateauStart = last;
                double finalProbability = samples.getYValue(series, last);
                while (plateauStart > 0 && Math.abs(samples.getYValue(series, plateauStart - 1)
                        - finalProbability) <= PLATEAU_TOLERANCE) {
                    plateauStart--;
                }
                int visibleLast = Math.min(last, plateauStart + 2);
                visibleEnd = Math.max(visibleEnd, samples.getXValue(series, visibleLast));
            }
        }
        if (visibleEnd > 0.0) {
            plot.getDomainAxis().setRange(0.0, visibleEnd);
        }

        Files.createDirectories(output.toAbsolutePath().getParent());
        ChartUtils.saveChartAsPNG(output.toFile(), chart, 1000, 560);
    }
}
