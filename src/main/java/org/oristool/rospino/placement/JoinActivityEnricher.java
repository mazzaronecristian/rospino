package org.oristool.rospino.placement;

import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.activitytypes.ActivityEnumType;
import org.oristool.eulero.modeling.stochastictime.DeterministicTime;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Adds explicit, zero-duration joins at sequence boundaries before placement. */
public class JoinActivityEnricher {
    /**
     * Enriches the service tree in place and returns a Service that also contains the new Simples.
     * The original resource requirements are preserved; generated joins require no cores.
     */
    public static Service enrich(Service service) {
        Objects.requireNonNull(service, "Service mancante");
        Set<String> names = new HashSet<>();
        collectNames(service.getActivity(), names);
        enrichActivity(service.getActivity(), names);

        Service enriched = new Service(service.getActivity());
        for (Map.Entry<Simple, Integer> entry : service.getResourcesPerSimple().entrySet()) {
            enriched.setResourcesRequired(entry.getKey(), entry.getValue());
        }
        for (Simple simple : enriched.getResourcesPerSimple().keySet()) {
            if (simple instanceof JoinSimple) {
                enriched.setResourcesRequired(simple, 1);
            }
        }
        return enriched;
    }

    private static void enrichActivity(Activity activity, Set<String> names) {
        if (!(activity instanceof Composite)) {
            return;
        }
        List<Activity> children = activity.activities();
        if (children == null) {
            return;
        }
        // First process nested sequences, so a successor's first activity is already known.
        for (Activity child : children) {
            enrichActivity(child, names);
        }
        if (activity.type() != ActivityEnumType.SEQ || children.size() < 2) {
            return;
        }

        List<Activity> result = new ArrayList<>(children.size());
        result.add(children.getFirst());
        for (int i = 1; i < children.size(); i++) {
            Activity previous = children.get(i - 1);
            Activity next = children.get(i);
            Activity tail = lastActivity(previous);
            if (tail.type() == ActivityEnumType.AND) {
                Activity first = firstActivity(next);
                if (next.type() == ActivityEnumType.AND || next.type() == ActivityEnumType.XOR
                        || !(first instanceof Simple)) {
                    JoinSimple join = new JoinSimple(uniqueName(tail.name() + "_join", names));
                    join.addPrecondition(previous);
                    if (next.pre().contains(previous)) {
                        next.removePrecondition(previous);
                    }
                    next.addPrecondition(join);
                    result.add(join);
                } else {
                    // A Simple, or the first Simple of a following SEQ, is the join itself.
                    first.addPrecondition(previous);
                }
            }
            result.add(next);
        }
        activity.setActivities(result);
        if (activity.getType() != null) {
            activity.getType().setChildren(new ArrayList<>(result));
        }
    }

    private static Activity firstActivity(Activity activity) {
        Activity current = activity;
        while (current.type() == ActivityEnumType.SEQ && current.activities() != null
                && !current.activities().isEmpty()) {
            current = current.activities().getFirst();
        }
        return current;
    }

    private static Activity lastActivity(Activity activity) {
        Activity current = activity;
        while (current.type() == ActivityEnumType.SEQ && current.activities() != null
                && !current.activities().isEmpty()) {
            current = current.activities().getLast();
        }
        return current;
    }

    private static void collectNames(Activity activity, Set<String> names) {
        names.add(activity.name());
        if (activity.activities() != null) {
            for (Activity child : activity.activities()) {
                collectNames(child, names);
            }
        }
    }

    private static String uniqueName(String base, Set<String> names) {
        String name = base;
        for (int suffix = 2; !names.add(name); suffix++) {
            name = base + "_" + suffix;
        }
        return name;
    }

    /** Marker used to retain the zero-resource requirement on repeated enrichment. */
    private static final class JoinSimple extends Simple {
        private JoinSimple(String name) {
            super(name, new DeterministicTime(BigDecimal.ZERO));
        }
    }
}