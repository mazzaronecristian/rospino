package org.oristool.rospino.placement;

import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Simple;
import org.oristool.rospino.computingNodes.AbstractNode;
import org.oristool.rospino.computingNodes.NetworkGraph;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/** Assegna ogni attività a un nodo idoneo scelto casualmente, senza considerare la rete. */
public class RandomPlacementBuilder extends PlacementBuilder {
    private final Random random;

    public RandomPlacementBuilder() {
        this(new Random());
    }

    /** Permette di riprodurre le scelte fornendo un generatore con seed noto. */
    public RandomPlacementBuilder(Random random) {
        this.random = Objects.requireNonNull(random, "Generatore casuale mancante");
    }

    @Override
    public Placement build() {
        Service service = Objects.requireNonNull(getWorkflow(), "Workflow mancante");
        NetworkGraph network = Objects.requireNonNull(getNetworkGraph(), "Grafo di rete mancante");
        service = JoinActivityEnricher.enrich(service);

        Map<Activity, AbstractNode> assignments = new LinkedHashMap<>();
        Map<AbstractNode, Double> remainingCores = new LinkedHashMap<>();
        for (AbstractNode node : network.getGraph().nodes()) {
            remainingCores.put(node, node.getAvailableCores());
        }

        for (Map.Entry<Simple, Integer> activity : service.getResourcesPerSimple().entrySet()) {
            int demand = activity.getValue();
            List<AbstractNode> candidates = new ArrayList<>();
            for (Map.Entry<AbstractNode, Double> node : remainingCores.entrySet()) {
                if (node.getValue() >= demand && node.getKey().canHost(demand)) {
                    candidates.add(node.getKey());
                }
            }
            if (candidates.isEmpty()) {
                throw new IllegalStateException("Placement impossibile per la Simple: " + activity.getKey().name());
            }
            AbstractNode selected = candidates.get(random.nextInt(candidates.size()));
            assignments.put(activity.getKey(), selected);
            remainingCores.put(selected, remainingCores.get(selected) - demand);
        }

        for (Map.Entry<AbstractNode, Double> entry : remainingCores.entrySet()) {
            if (Double.compare(entry.getKey().getAvailableCores(), entry.getValue()) != 0) {
                entry.getKey().setAvailableCores(entry.getValue());
            }
        }
        return new Placement(service, assignments, network);
    }
}
