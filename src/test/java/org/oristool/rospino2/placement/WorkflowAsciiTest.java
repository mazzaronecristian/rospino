package org.oristool.rospino2.placement;

import org.junit.jupiter.api.Test;
import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.activitytypes.ActivityEnumType;
import org.oristool.eulero.modeling.stochastictime.UniformTime;
import org.oristool.rospino2.computingNodes.AbstractNode;
import org.oristool.rospino2.computingNodes.BidirectionalWeightedGraph;
import org.oristool.rospino2.computingNodes.NetworkGraph;
import org.oristool.rospino2.computingNodes.RospinoNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Console diagrams for the same workflow before and after each placement step. */
class WorkflowAsciiTest {
    @Test
    void drawsWorkflowBeforeAndAfterPlacementAndBuildWorkflow() {
        Simple a = new Simple("A", new UniformTime(1, 1));
        Simple b = new Simple("B", new UniformTime(1, 1));
        Simple c = new Simple("C", new UniformTime(1, 1));
        b.addPrecondition(a);
        c.addPrecondition(b);
        Composite group = composite("gruppo", b, c);
        Composite root = composite("workflow", a, group);
        Service service = new Service(root);

        RospinoNode first = new RospinoNode(1, 1);
        RospinoNode second = new RospinoNode(2, 2);
        BidirectionalWeightedGraph<AbstractNode> graph = new BidirectionalWeightedGraph<>();
        graph.addNode(first);
        graph.addNode(second);
        graph.addEdge(first, second, new UniformTime(1, 1));
        SimplePlacementBuilder builder = new SimplePlacementBuilder();
        builder.setWorkflow(service);
        builder.setNetworkGraph(new NetworkGraph(graph));

        String beforePlacement = draw(root, Map.of());
        print("Prima del placement", beforePlacement);
        Placement placement = builder.build();
        String afterPlacement = draw(root, placement.getAssignments());
        print("Dopo il placement / prima di buildWorkflow()", afterPlacement);
        Activity result = placement.buildWorkflow();
        String afterBuild = draw(result, placement.getAssignments());
        print("Dopo buildWorkflow()", afterBuild);

        assertSame(root, result);
        assertTrue(beforePlacement.contains("(A #"));
        assertTrue(beforePlacement.contains("+-- Composite gruppo"));
        assertTrue(beforePlacement.contains("(A #1) --> (B #3)"));
        assertTrue(beforePlacement.contains("(B #3) --> (C #4)"));
        assertSame(first, placement.getAssignments().get(a));
        assertSame(second, placement.getAssignments().get(b));
        assertTrue(afterPlacement.contains("nodo 1"));
        assertTrue(afterBuild.contains("A_B_hop1"));
        assertFalse(afterBuild.contains("(A #1) --> (B #3)"));
    }

    @Test
    void drawsSequenceBeforeAndAfterPlacementAndbuildWorkflow() {
        drawCompositeScenario(ActivityEnumType.SEQ);
    }

    @Test
    void drawsXorBeforeAndAfterPlacementAndbuildWorkflow() {
        drawCompositeScenario(ActivityEnumType.XOR);
    }

    @Test
    void drawsAndBeforeAndAfterPlacementAndbuildWorkflow() {
        drawCompositeScenario(ActivityEnumType.AND);
    }

    private static void drawCompositeScenario(ActivityEnumType type) {
        Simple a = new Simple("A", new UniformTime(1, 1));
        Simple b = new Simple("B", new UniformTime(1, 1));
        if (type == ActivityEnumType.SEQ) b.addPrecondition(a);
        Composite group = composite("workflow", a,b);
        Simple c = new Simple("C", new UniformTime(1, 1));
        c.addPrecondition(group);
        Composite root = composite("workflow", group, c);
        group.setEnumType(type);
        root.setEnumType(ActivityEnumType.SEQ);
        Service service = new Service(root);
        RospinoNode first = new RospinoNode(1, 1);
        RospinoNode second = new RospinoNode(2, 1);
        RospinoNode third = new RospinoNode(3, 1);
        BidirectionalWeightedGraph<AbstractNode> graph = new BidirectionalWeightedGraph<>();
        graph.addEdge(first, second, new UniformTime(1, 1));
        graph.addEdge(second, third, new UniformTime(2, 2));
        graph.addEdge(first, third, new UniformTime(1, 1));
        SimplePlacementBuilder builder = new SimplePlacementBuilder();
        builder.setWorkflow(service);
        builder.setNetworkGraph(new NetworkGraph(graph));

        String before = draw(root, Map.of());
        print(type + " - prima del placement", before);
        Placement placement = builder.build();
        String placed = draw(root, placement.getAssignments());
        print(type + " - dopo il placement / prima di buildWorkflow()", placed);
        Activity result = placement.buildWorkflow();
        String built = draw(result, placement.getAssignments());
        print(type + " - dopo buildWorkflow()", built);

        assertSame(root, result);
    }

    private static Composite composite(String name, Activity... children) {
        Composite composite = new Composite();
        composite.setName(name);
        composite.addPrecondition();
        composite.setActivities(List.of(children));
        return composite;
    }

    private static void print(String title, String diagram) {
        System.out.println("\n=== " + title + " ===\n" + diagram);
    }

    /** The tree groups activities; the edge list connects the same numbered vertices. */
    private static String draw(Activity root, Map<Activity, AbstractNode> assignments) {
        List<Activity> activities = new ArrayList<>();
        Map<Activity, Integer> ids = new IdentityHashMap<>();
        collect(root, activities, ids);
        StringBuilder out = new StringBuilder();
        tree(root, "", out, ids, assignments,
                Collections.newSetFromMap(new IdentityHashMap<>()));
        out.append("Dipendenze (post/pre):\n");
        Set<String> edges = new java.util.LinkedHashSet<>();
        for (Activity activity : activities) {
            for (Activity target : activity.post()) {
                edge(activity, target, ids, edges);
            }
            for (Activity source : activity.pre()) {
                edge(source, activity, ids, edges);
            }
        }
        if (edges.isEmpty()) out.append("  (nessuna)\n");
        else edges.forEach(edge -> out.append("  ").append(edge).append('\n'));
        return out.toString();
    }

    private static void collect(Activity activity, List<Activity> activities, Map<Activity, Integer> ids) {
        if (ids.containsKey(activity)) return;
        ids.put(activity, ids.size());
        activities.add(activity);
        if (activity.activities() != null) {
            for (Activity child : activity.activities()) collect(child, activities, ids);
        }
    }

    private static void tree(Activity activity, String indent, StringBuilder out,
                             Map<Activity, Integer> ids, Map<Activity, AbstractNode> assignments,
                             Set<Activity> visited) {
        out.append(indent).append("+-- ");
        if (activity instanceof Simple) {
            out.append(label(activity, ids));
            AbstractNode node = assignments.get(activity);
            if (node != null) out.append(" [nodo ").append(node.getId()).append(']');
        } else {
            out.append("Composite ").append(activity.name());
            if (activity.type() != null) out.append(" [").append(activity.type()).append(']');
            out.append(" #").append(ids.get(activity));
        }
        if (!visited.add(activity)) {
            out.append(" (gia visitata)\n");
            return;
        }
        out.append('\n');
        if (activity.activities() != null) {
            for (Activity child : activity.activities()) tree(child, indent + "|   ", out, ids, assignments, visited);
        }
    }

    private static void edge(Activity source, Activity target, Map<Activity, Integer> ids, Set<String> edges) {
        edges.add(label(source, ids) + " --> " + label(target, ids));
    }

    private static String label(Activity activity, Map<Activity, Integer> ids) {
        String id = ids.containsKey(activity) ? "#" + ids.get(activity) : "esterna";
        String text = activity.name() + " " + id;
        return activity instanceof Simple ? "(" + text + ")" : "[" + text + "]";
    }
}