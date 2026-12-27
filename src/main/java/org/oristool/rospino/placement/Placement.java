package org.oristool.rospino.placement;

import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.ModelFactory;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.activitytypes.ActivityEnumType;
import org.oristool.eulero.modeling.activitytypes.ANDType;
import org.oristool.eulero.modeling.activitytypes.SEQType;
import org.oristool.eulero.modeling.activitytypes.XORType;
import org.oristool.eulero.modeling.stochastictime.StochasticTime;
import org.oristool.rospino.computingNodes.AbstractNode;
import org.oristool.rospino.computingNodes.WeightedGraph;
import org.oristool.rospino.computingNodes.NetworkGraph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Questa entità effettua il placement del workflow Eulero sulla rete descritta da {@code networkGraph}.
 * La mappa {@code assignments} memorizza l'associazione tra le attività e i nodi assegnati.
 */
public class Placement {

    /**
     * Mappa con come chiavi le attività e come valori i nodi a cui sono assegnate.
     */
    private final Map<Activity, AbstractNode> assignments;
    private Service workflow;
    private final NetworkGraph networkGraph;
    private boolean workflowBuilt;
    private final Map<Simple, Simple> clones = new IdentityHashMap<>();
    private final List<Simple> generatedHops = new ArrayList<>();

    public Placement(Service workflow, Map<Activity, AbstractNode> assignments, NetworkGraph networkGraph) {
        this.assignments = new LinkedHashMap<>(assignments);
        this.networkGraph = networkGraph;
        this.workflow = workflow;
    }

    public Service getWorkflow() {
        return workflow;
    }

    public Map<Activity, AbstractNode> getAssignments() {
        return assignments;
    }

    public NetworkGraph getNetworkGraph() {
        return networkGraph;
    }

    /**
     * Inserisce una Simple per ogni arco del percorso di rete di costo LFT minimo.
     * I passaggi derivano dalle precondizioni e dalla struttura SEQ/XOR/AND: le
     * alternative XOR conservano i propri salti e i trasferimenti simultanei
     * partono in parallelo. I salti non consumano risorse di calcolo.
     *
     * <p>I percorsi vengono verificati prima della modifica; una seconda chiamata
     * restituisce la stessa radice senza aggiungere altre attività.
     */
    public Activity buildWorkflow() {
        Activity root = Objects.requireNonNull(workflow, "Workflow mancante").getActivity();
        if (workflowBuilt) {
            return root;
        }
        WeightedGraph<AbstractNode> graph =
                Objects.requireNonNull(networkGraph, "Grafo di rete mancante").getGraph();

        if (hasDistributableChoice(root)) {
            prevalidate(root, graph);
            Set<String> expansionNames = new LinkedHashSet<>();
            List<Activity> originalActivities = new ArrayList<>();
            collectActivities(root, Collections.newSetFromMap(new IdentityHashMap<>()), originalActivities);
            for (Activity activity : originalActivities) expansionNames.add(activity.name());
            distributeChoices(root, expansionNames);
        }

        List<Activity> activities = new ArrayList<>();
        Set<Activity> included = Collections.newSetFromMap(new IdentityHashMap<>());
        collectActivities(root, included, activities);

        Map<Activity, Boundaries> boundaries = new IdentityHashMap<>();
        Set<Dependency> dependencies = new LinkedHashSet<>();
        findBoundaries(root, boundaries, dependencies);

        for (Simple simple : workflow.getResourcesPerSimple().keySet()) {
            AbstractNode node = assignments.get(simple);
            if (node == null || !graph.hasNode(node)) {
                throw new IllegalStateException("Assegnazione mancante o nodo sconosciuto per: " + simple.name());
            }
        }

        Set<Activity> synthetic = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Activity activity : activities) {
            if (activity instanceof Composite composite && composite.getType() != null) {
                synthetic.add(composite.begin());
                synthetic.add(composite.end());
            }
        }
        for (Activity activity : activities) {
            for (Activity predecessor : activity.pre()) {
                if (synthetic.contains(predecessor)) continue;
                if (!included.contains(predecessor)) {
                    throw new IllegalArgumentException("Precondition esterna al Service: " + predecessor);
                }
                connect(boundaries.get(predecessor).exits(), boundaries.get(activity).entries(), dependencies);
            }
        }

        List<Transfer> transfers = new ArrayList<>();
        for (Dependency dependency : dependencies) {
            AbstractNode sourceNode = assignments.get(dependency.source());
            AbstractNode targetNode = assignments.get(dependency.target());
            if (sourceNode.equals(targetNode)) {
                continue;
            }
            List<AbstractNode> path = graph.bestPath(sourceNode, targetNode)
                    .orElseThrow(() -> new IllegalStateException(
                            "Nessun percorso tra " + dependency.source().name() + " e " + dependency.target().name()));
            List<StochasticTime> weights = new ArrayList<>(path.size() - 1);
            for (int i = 1; i < path.size(); i++) {
                weights.add(graph.getWeight(path.get(i - 1), path.get(i))
                        .orElseThrow(() -> new IllegalStateException("Percorso di rete senza peso")));
            }
            transfers.add(new Transfer(dependency.source(), dependency.target(), weights));
        }

        if (!transfers.isEmpty()) {
            Set<String> names = new LinkedHashSet<>();
            Map<Simple, List<List<Simple>>> outgoing = new IdentityHashMap<>();
            for (Activity activity : activities) {
                names.add(activity.name());
            }
            for (Transfer transfer : transfers) {
                Activity previous = transfer.source();
                List<Simple> hops = new ArrayList<>();
                int hopIndex = 1;
                for (StochasticTime weight : transfer.weights()) {
                    String baseName = transfer.source().name() + "_" + transfer.target().name()
                            + "_hop" + hopIndex++;
                    String name = baseName;
                    int suffix = 2;
                    while (!names.add(name)) {
                        name = baseName + "_" + suffix++;
                    }
                    Simple hop = new Simple(name, weight);
                    hop.addPrecondition(previous);
                    hops.add(hop);
                    generatedHops.add(hop);
                    previous = hop;
                }
                attach(root, transfer.source(), transfer.target(), hops);
                outgoing.computeIfAbsent(transfer.source(), ignored -> new ArrayList<>()).add(hops);
            }
            parallelizeOutgoing(root, outgoing, names);
        }
        Service result = new Service(root);
        for (Map.Entry<Simple, Integer> entry : workflow.getResourcesPerSimple().entrySet()) {
            if (result.getResourcesPerSimple().containsKey(entry.getKey())) {
                result.setResourcesRequired(entry.getKey(), entry.getValue());
            }
        }
        for (Map.Entry<Simple, Simple> entry : clones.entrySet()) {
            Integer requirement = workflow.getResourcesPerSimple().get(entry.getValue());
            if (requirement != null) result.setResourcesRequired(entry.getKey(), requirement);
        }
        for (Simple hop : generatedHops) result.setResourcesRequired(hop, 0);
        workflow = result;
        workflowBuilt = true;
        return root;
    }

    private void collectActivities(Activity activity, Set<Activity> visited, List<Activity> result) {
        if (activity == null || !visited.add(activity)) {
            return;
        }
        result.add(activity);
        if (activity.activities() != null) {
            for (Activity child : activity.activities()) {
                collectActivities(child, visited, result);
            }
        }
    }

    private Boundaries findBoundaries(Activity activity, Map<Activity, Boundaries> cache,
                                     Set<Dependency> dependencies) {
        if (activity instanceof Simple simple) {
            Boundaries result = new Boundaries(List.of(simple), List.of(simple));
            cache.put(activity, result);
            return result;
        }
        List<Activity> children = activity.activities();
        if (children == null || children.isEmpty()) {
            Boundaries result = new Boundaries(List.of(), List.of());
            cache.put(activity, result);
            return result;
        }
        List<Boundaries> parts = new ArrayList<>();
        for (Activity child : children) parts.add(findBoundaries(child, cache, dependencies));
        Boundaries result;
        if (activity.type() == ActivityEnumType.SEQ) {
            for (int i = 1; i < parts.size(); i++) {
                connect(parts.get(i - 1).exits(), parts.get(i).entries(), dependencies);
            }
            result = new Boundaries(parts.getFirst().entries(), parts.getLast().exits());
        } else {
            List<Simple> entries = new ArrayList<>(), exits = new ArrayList<>();
            for (Boundaries part : parts) {
                entries.addAll(part.entries()); exits.addAll(part.exits());
            }
            if (activity.type() == null) {
                Set<Activity> nested = Collections.newSetFromMap(new IdentityHashMap<>());
                collectActivities(activity, nested, new ArrayList<>());
                for (Activity dependent : nested) {
                    if (dependent == activity) continue;
                    for (Activity prerequisite : dependent.pre()) {
                        if (nested.contains(prerequisite)) {
                            entries.removeAll(cache.get(dependent).entries());
                            exits.removeAll(cache.get(prerequisite).exits());
                        }
                    }
                }
            }
            result = new Boundaries(entries, exits);
        }
        cache.put(activity, result);
        return result;
    }

    private void connect(List<Simple> sources, List<Simple> targets, Set<Dependency> dependencies) {
        for (Simple source : sources) for (Simple target : targets) {
            if (source == target) throw new IllegalArgumentException("Dipendenza circolare per: " + source.name());
            dependencies.add(new Dependency(source, target));
        }
    }

    private void attach(Activity root, Simple source, Simple target, List<Simple> hops) {
        List<Activity> sourcePath = path(root, source);
        List<Activity> targetPath = path(root, target);
        int common = 0;
        while (common < Math.min(sourcePath.size(), targetPath.size())
                && sourcePath.get(common) == targetPath.get(common)) common++;
        boolean leavingComposite = common < sourcePath.size() - 1;
        boolean enteringComposite = common < targetPath.size() - 1;

        if (leavingComposite) {
            insertNear(root, source, hops, false);
        } else if (enteringComposite) {
            insertNear(root, target, hops, true);
            Activity targetComposite = targetPath.get(common);
            if (targetComposite.getType() != null) {
                if (hops.getFirst().pre().contains(source)) {
                    hops.getFirst().removePrecondition(source);
                }
                targetComposite.addPrecondition(source);
            }
        } else {
            Activity parent = parentOf(root, source);
            if (parent == null) throw new IllegalArgumentException("Simple fuori dal workflow");
            if (parent.type() == ActivityEnumType.SEQ) {
                insertNear(root, source, hops, false);
            } else {
                List<Activity> children = new ArrayList<>(root.activities());
                children.addAll(hops);
                setChildren(root, children);
            }
        }

        if (target.pre().contains(source)) target.removePrecondition(source);
        if (enteringComposite && !leavingComposite) {
            Activity firstInside = targetPath.get(common);
            if (firstInside.type() == null && firstInside.pre().contains(source)) {
                firstInside.removePrecondition(source);
            }
        }
        if (leavingComposite && !enteringComposite) {
            Activity lastInside = sourcePath.get(common);
            if (lastInside.type() == null && target.pre().contains(lastInside)) {
                target.removePrecondition(lastInside);
            }
        }
        // A successor of an XOR waits for the selected branch to finish, rather
        // than requiring a hop from every mutually exclusive alternative.
        Activity sourceXor = leavingComposite && sourcePath.get(common).type() == ActivityEnumType.XOR
                ? sourcePath.get(common) : null;
        Activity destination = enteringComposite ? targetPath.get(common) : target;
        if (sourceXor != null && !destination.pre().contains(sourceXor)) {
            destination.addPrecondition(sourceXor);
        } else if (sourceXor == null && leavingComposite
                && sourcePath.get(common).getType() != null) {
            destination.addPrecondition(sourcePath.get(common));
        } else if (sourceXor == null) {
            target.addPrecondition(hops.getLast());
        }
    }

    private void insertNear(Activity root, Simple anchor, List<Simple> hops, boolean before) {
        Activity parent = parentOf(root, anchor);
        if (parent == null) throw new IllegalArgumentException("Simple fuori dal workflow");
        List<Activity> children = new ArrayList<>(parent.activities());
        int index = children.indexOf(anchor);
        if (parent instanceof Composite composite && parent.type() == ActivityEnumType.SEQ
                && parent.getType() != null) {
            if (before && index == 0 && anchor.pre().contains(composite.begin())) {
                anchor.removePrecondition(composite.begin());
                hops.getFirst().addPrecondition(composite.begin());
            }
            if (!before && index == children.size() - 1
                    && composite.end().pre().contains(anchor)) {
                composite.end().removePrecondition(anchor);
                composite.end().addPrecondition(hops.getLast());
            }
        }
        if (parent.type() == ActivityEnumType.XOR || parent.type() == ActivityEnumType.AND) {
            List<Activity> branch = new ArrayList<>();
            if (before) branch.addAll(hops);
            branch.add(anchor);
            if (!before) branch.addAll(hops);
            Composite sequence;
            if (parent.getType() == null) {
                sequence = new Composite();
                sequence.setName(anchor.name() + "_network_sequence");
                sequence.setEnumType(ActivityEnumType.SEQ);
                sequence.setActivities(branch);
            } else {
                sequence = ModelFactory.sequence(branch.toArray(Activity[]::new));
            }
            if (parent instanceof Composite composite && parent.getType() != null) {
                if (anchor.pre().contains(composite.begin())) {
                    anchor.removePrecondition(composite.begin());
                    sequence.addPrecondition(composite.begin());
                }
                if (composite.end().pre().contains(anchor)) {
                    composite.end().removePrecondition(anchor);
                    composite.end().addPrecondition(sequence);
                }
            }
            children.set(index, sequence);
        } else {
            children.addAll(before ? index : index + 1, hops);
        }
        setChildren(parent, children);
    }

    private void setChildren(Activity parent, List<Activity> children) {
        parent.setActivities(children);
        if (parent.getType() != null) parent.getType().setChildren(new ArrayList<>(children));
    }

    private void parallelizeOutgoing(Activity root, Map<Simple, List<List<Simple>>> outgoing,
                                     Set<String> names) {
        for (Map.Entry<Simple, List<List<Simple>>> entry : outgoing.entrySet()) {
            List<List<Simple>> routes = entry.getValue();
            if (routes.size() < 2) continue;
            Simple source = entry.getKey();
            Activity parent = parentOf(root, source);
            if (!(parent instanceof Composite sequence) || parent.type() != ActivityEnumType.SEQ) continue;
            List<Activity> children = new ArrayList<>(parent.activities());
            Set<Activity> routeActivities = Collections.newSetFromMap(new IdentityHashMap<>());
            for (List<Simple> route : routes) routeActivities.addAll(route);
            if (!children.containsAll(routeActivities)) continue;

            List<Activity> branches = new ArrayList<>();
            for (List<Simple> route : routes) {
                Simple first = route.getFirst();
                if (first.pre().contains(source)) first.removePrecondition(source);
                if (parent.getType() != null) {
                    branches.add(ModelFactory.sequence(route.toArray(Activity[]::new)));
                } else {
                    Composite branch = new Composite();
                    branch.setName(unique(source.name() + "_network_path", names));
                    branch.setEnumType(ActivityEnumType.SEQ);
                    branch.setActivities(new ArrayList<>(route));
                    branches.add(branch);
                }
            }
            Composite fork;
            if (parent.getType() != null) {
                fork = ModelFactory.forkJoin(branches.toArray(Activity[]::new));
            } else {
                fork = new Composite();
                fork.setName(unique(source.name() + "_network_fork", names));
                fork.setEnumType(ActivityEnumType.AND);
                fork.setActivities(branches);
            }
            fork.addPrecondition(source);

            for (Activity dependency : new ArrayList<>(sequence.end() == null
                    ? List.<Activity>of() : sequence.end().pre())) {
                if (routeActivities.contains(dependency)) {
                    sequence.end().removePrecondition(dependency);
                    sequence.end().addPrecondition(fork);
                }
            }
            for (Activity child : children) {
                if (routeActivities.contains(child)) continue;
                for (Activity prerequisite : new ArrayList<>(child.pre())) {
                    if (routeActivities.contains(prerequisite)) {
                        child.removePrecondition(prerequisite);
                        child.addPrecondition(fork);
                    }
                }
            }
            int index = children.indexOf(source);
            children.removeIf(routeActivities::contains);
            children.add(index + 1, fork);
            setChildren(parent, children);
        }
    }

    private Activity parentOf(Activity current, Activity sought) {
        if (current.activities() == null) return null;
        for (Activity child : current.activities()) {
            if (child == sought) return current;
            Activity found = parentOf(child, sought);
            if (found != null) return found;
        }
        return null;
    }

    private List<Activity> path(Activity root, Activity sought) {
        List<Activity> result = new ArrayList<>();
        if (!findPath(root, sought, result)) throw new IllegalArgumentException("Simple fuori dal workflow");
        return result;
    }

    private boolean findPath(Activity current, Activity sought, List<Activity> result) {
        result.add(current);
        if (current == sought) return true;
        if (current.activities() != null) for (Activity child : current.activities()) {
            if (findPath(child, sought, result)) return true;
        }
        result.removeLast();
        return false;
    }

    private boolean hasDistributableChoice(Activity activity) {
        List<Activity> children = activity.activities();
        if (children == null) return false;
        if (activity.type() == ActivityEnumType.SEQ || activity.type() == null) {
            for (int i = 1; i < children.size(); i++) {
                if (canDistributeChoice(children.get(i - 1), children.get(i))
                        && (activity.type() == ActivityEnumType.SEQ
                            || children.get(i).pre().contains(children.get(i - 1)))) return true;
            }
        }
        for (Activity child : children) if (hasDistributableChoice(child)) return true;
        return false;
    }

    private boolean canDistributeChoice(Activity source, Activity target) {
        if (source.type() != ActivityEnumType.XOR) return false;
        if (target.type() == ActivityEnumType.XOR) return true;
        // Give each source alternative its own fork so that each destination
        // can start as soon as its own message arrives.
        return target.type() == ActivityEnumType.AND
                && source.activities().stream().allMatch(Simple.class::isInstance)
                && source.activities().stream().map(assignments::get).distinct().limit(2).count() == 2;
    }

    private void prevalidate(Activity root, WeightedGraph<AbstractNode> graph) {
        Map<Activity, Boundaries> bounds = new IdentityHashMap<>();
        Set<Dependency> edges = new LinkedHashSet<>();
        findBoundaries(root, bounds, edges);
        List<Activity> activities = new ArrayList<>();
        Set<Activity> included = Collections.newSetFromMap(new IdentityHashMap<>());
        collectActivities(root, included, activities);
        Set<Activity> synthetic = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Activity activity : activities) {
            if (activity instanceof Composite composite && composite.getType() != null) {
                synthetic.add(composite.begin());
                synthetic.add(composite.end());
            }
        }
        for (Activity activity : activities) {
            if (activity instanceof Simple simple) {
                AbstractNode node = assignments.get(simple);
                if (node == null || !graph.hasNode(node)) {
                    throw new IllegalStateException("Assegnazione mancante o nodo sconosciuto per: " + simple.name());
                }
            }
            for (Activity predecessor : activity.pre()) {
                if (synthetic.contains(predecessor)) continue;
                if (!included.contains(predecessor)) {
                    throw new IllegalArgumentException("Precondition esterna al Service: " + predecessor);
                }
                connect(bounds.get(predecessor).exits(), bounds.get(activity).entries(), edges);
            }
        }
        for (Dependency edge : edges) {
            AbstractNode from = assignments.get(edge.source()), to = assignments.get(edge.target());
            if (!from.equals(to) && graph.bestPath(from, to).isEmpty()) {
                throw new IllegalStateException("Nessun percorso tra " + edge.source().name()
                        + " e " + edge.target().name());
            }
        }
    }

    private void distributeChoices(Activity activity, Set<String> names) {
        if (!(activity instanceof Composite composite) || activity.activities() == null) return;
        for (Activity child : new ArrayList<>(activity.activities())) distributeChoices(child, names);
        if (activity.type() != ActivityEnumType.SEQ && activity.type() != null) return;
        List<Activity> children = new ArrayList<>(activity.activities());
        for (int i = 1; i < children.size(); i++) {
            if (!canDistributeChoice(children.get(i - 1), children.get(i))) continue;
            if (activity.type() == null && !children.get(i).pre().contains(children.get(i - 1))) continue;
            Composite first = (Composite) children.get(i - 1);
            Composite second = (Composite) children.get(i);
            List<Activity> externalSuccessors = new ArrayList<>(second.post());
            List<Activity> alternatives = new ArrayList<>();
            List<Activity> sources = new ArrayList<>(first.activities());
            for (int branch = 0; branch < sources.size(); branch++) {
                Activity target = branch == 0 ? second : cloneTree(second, names);
                Activity source = sources.get(branch);
                Composite sequence;
                if (first.getType() != null) {
                    sequence = ModelFactory.sequence(source, target);
                } else {
                    sequence = new Composite();
                    sequence.setName(unique(source.name() + "_" + target.name() + "_path", names));
                    sequence.setEnumType(ActivityEnumType.SEQ);
                    sequence.setActivities(new ArrayList<>(List.of(source, target)));
                }
                alternatives.add(sequence);
            }
            if (second.pre().contains(first)) second.removePrecondition(first);
            for (Activity successor : externalSuccessors) {
                successor.removePrecondition(second);
                successor.addPrecondition(first);
            }
            setChildren(first, alternatives);
            children.remove(i);
            setChildren(composite, children);
            i--;
        }
    }

    private Activity cloneTree(Activity original, Set<String> names) {
        Map<Activity, Activity> copied = new IdentityHashMap<>();
        Activity clone = cloneNodes(original, names, copied);
        for (Map.Entry<Activity, Activity> entry : copied.entrySet()) {
            for (Activity prerequisite : entry.getKey().pre()) {
                Activity clonedPrerequisite = copied.get(prerequisite);
                if (clonedPrerequisite != null) entry.getValue().addPrecondition(clonedPrerequisite);
            }
        }
        return clone;
    }

    private Activity cloneNodes(Activity original, Set<String> names, Map<Activity, Activity> copied) {
        String name = unique(original.name() + "_copy", names);
        if (original instanceof Simple simple) {
            Simple clone = new Simple(name, simple.getPdf());
            copied.put(original, clone);
            clones.put(clone, clones.getOrDefault(simple, simple));
            assignments.put(clone, assignments.get(simple));
            return clone;
        }
        List<Activity> children = new ArrayList<>();
        for (Activity child : original.activities()) children.add(cloneNodes(child, names, copied));
        Composite clone;
        if (original.getType() instanceof XORType xor) {
            clone = new Composite(name,
                    new XORType(new ArrayList<>(children), new ArrayList<>(xor.probs())), original.type());
        } else if (original.getType() instanceof SEQType) {
            clone = new Composite(name, new SEQType(new ArrayList<>(children)), original.type());
            ((SEQType) clone.getType()).initPreconditions(clone, children.toArray(Activity[]::new));
        } else if (original.getType() instanceof ANDType) {
            clone = new Composite(name, new ANDType(new ArrayList<>(children)), original.type());
            ((ANDType) clone.getType()).initPreconditions(clone, children.toArray(Activity[]::new));
        } else {
            clone = new Composite();
            clone.setName(name);
            clone.setEnumType(original.type());
        }
        clone.setActivities(children);
        copied.put(original, clone);
        return clone;
    }

    private String unique(String base, Set<String> names) {
        String candidate = base;
        for (int suffix = 2; !names.add(candidate); suffix++) candidate = base + "_" + suffix;
        return candidate;
    }

    private record Boundaries(List<Simple> entries, List<Simple> exits) { }

    private record Dependency(Simple source, Simple target) { }

    private record Transfer(Simple source, Simple target, List<StochasticTime> weights) { }
}
