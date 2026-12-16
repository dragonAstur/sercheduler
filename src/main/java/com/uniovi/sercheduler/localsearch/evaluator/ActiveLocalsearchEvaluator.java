package com.uniovi.sercheduler.localsearch.evaluator;

import com.uniovi.sercheduler.dto.Host;
import com.uniovi.sercheduler.dto.InstanceData;
import com.uniovi.sercheduler.dto.Task;
import com.uniovi.sercheduler.jmetal.problem.SchedulePermutationSolution;
import com.uniovi.sercheduler.localsearch.movement.*;
import com.uniovi.sercheduler.localsearch.operator.NeighborUtils;
import com.uniovi.sercheduler.service.FitnessInfo;
import com.uniovi.sercheduler.service.PlanPair;
import com.uniovi.sercheduler.service.TaskSchedule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluador para planificaciones ACTIVAS (serial SGS con inserción en huecos).
 *
 * <p>Cada tarea, en el orden del plan, se coloca en el primer hueco de su host que empieza
 * después de que todos sus padres hayan terminado y que es lo bastante largo para contenerla.
 *
 * <p>Qué es incremental y qué no:
 * <ul>
 *   <li><b>Duraciones: incrementales.</b> Para la solución original se calculan una vez
 *       ({@link #prepare}). Por cada vecino solo se recalculan las de las tareas con host
 *       cambiado y las de sus hijos (la duración de una tarea depende de su host y de los hosts
 *       de sus padres, nunca de los tiempos).</li>
 *   <li><b>Colocación: completa desde cero.</b> Se recorre todo el plan. Se ignora
 *       {@code movement.getFirstChangePosition()} a propósito: con huecos, heredar el prefijo
 *       exigiría reconstruir las líneas temporales de los hosts.</li>
 * </ul>
 *
 * <p>Las duraciones de la solución original NO se obtienen como {@code eft - ast}, sino que se
 * recalculan con la misma fórmula que usa la evaluación completa. Así el resultado incremental
 * coincide bit a bit con {@link #evaluateFull} (el redondeo de {@code (ast + d) - ast} podría
 * cambiar una decisión de encaje exacto en un hueco).
 *
 * <p>Supuestos: el plan es un orden topológico (los padres aparecen antes que sus hijos).
 * No es thread-safe: reutiliza buffers internos, igual que {@link SemiactiveLocalsearchEvaluator}.
 */
public class ActiveLocalsearchEvaluator implements IncrementalEvaluator<ActivePreparedEvaluation> {

    private final Map<String, Map<String, Double>> computationMatrix;
    private final Map<String, Map<String, Long>> networkMatrix;
    private final InstanceData instanceData;

    private final Map<String, Integer> taskIndexes = new HashMap<>();
    private final Map<String, Integer> hostIndexes = new HashMap<>();

    // Buffers de trabajo, reutilizados entre evaluaciones
    private final double[] taskAst;
    private final double[] taskEft;
    private final Host[] hostByTask;
    private final int[] affectedStamp;
    private int currentStamp = 0;
    private final HostTimeline[] timelines;

    public ActiveLocalsearchEvaluator(
            Map<String, Map<String, Double>> computationMatrix,
            Map<String, Map<String, Long>> networkMatrix,
            InstanceData instanceData) {

        this.computationMatrix = Map.copyOf(computationMatrix);
        this.networkMatrix = Map.copyOf(networkMatrix);
        this.instanceData = instanceData;

        for (String task : instanceData.workflow().keySet())
            taskIndexes.put(task, taskIndexes.size());
        for (String host : instanceData.hosts().keySet())
            hostIndexes.put(host, hostIndexes.size());

        this.taskAst = new double[taskIndexes.size()];
        this.taskEft = new double[taskIndexes.size()];
        this.hostByTask = new Host[taskIndexes.size()];
        this.affectedStamp = new int[taskIndexes.size()];

        this.timelines = new HostTimeline[hostIndexes.size()];
        for (int i = 0; i < timelines.length; i++)
            timelines[i] = new HostTimeline();
    }

    /**
     * Calcula las duraciones de la solución original. Llamar una vez por solución actual y
     * reutilizar el resultado para todos sus vecinos.
     */
    @Override
    public ActivePreparedEvaluation prepare(SchedulePermutationSolution originalSolution) {
        FitnessInfo info = originalSolution.getFitnessInfo();
        if (info == null)
            throw new IllegalArgumentException("The solution must have been evaluated first.");

        // Solo se usan los hosts del schedule original, no sus tiempos
        for (TaskSchedule ts : info.schedule())
            hostByTask[taskIndexes.get(ts.task().getName())] = ts.host();

        double[] base = new double[taskIndexes.size()];
        for (TaskSchedule ts : info.schedule())
            base[taskIndexes.get(ts.task().getName())] = computeDuration(ts.task(), ts.host());

        return new ActivePreparedEvaluation(base, info.fitness().get("makespan"));
    }

    /** Camino rápido para la búsqueda local: devuelve solo el makespan, sin crear objetos. */
    @Override
    public double computeMakespan(ActivePreparedEvaluation prepared, List<PlanPair> plan, Movement movement) {
        return schedulePlan(plan, prepared.baseDuration, movement);
    }

    /** Mejora de makespan respecto al original (positiva = mejora). */
    public double computeMakespanEnhancement(
            ActivePreparedEvaluation prepared, List<PlanPair> plan, Movement movement) {
        return prepared.originalMakespan - computeMakespan(prepared, plan, movement);
    }

    @Override
    public double computeMakespanEnhancement(
            SchedulePermutationSolution originalSolution,
            SchedulePermutationSolution generatedSolution,
            Movement movement) {
        return computeMakespanEnhancement(prepare(originalSolution), generatedSolution.getPlan(), movement);
    }

    /** Evalúa la solución generada y le asigna FitnessInfo y objetivos. */
    @Override
    public void evaluate(
            SchedulePermutationSolution originalSolution,
            SchedulePermutationSolution generatedSolution,
            Movement movement) {
        evaluate(prepare(originalSolution), generatedSolution, movement);
    }
    @Override
    public void evaluate(
            ActivePreparedEvaluation prepared,
            SchedulePermutationSolution generatedSolution,
            Movement movement) {

        List<PlanPair> plan = generatedSolution.getPlan();
        double makespan = schedulePlan(plan, prepared.baseDuration, movement);
        FitnessInfo info = buildFitnessInfo(plan, makespan);

        generatedSolution.setFitnessInfo(info);

        generatedSolution.objectives()[0] = info.fitness().get("makespan");
        generatedSolution.objectives()[1] = info.fitness().get("energy");
    }

    /**
     * Evaluación completa (todas las duraciones desde cero). Sirve para evaluar la solución
     * inicial y como oráculo en los tests del evaluador incremental.
     */
    public FitnessInfo evaluateFull(List<PlanPair> plan) {
        double makespan = schedulePlan(plan, null, null);
        return buildFitnessInfo(plan, makespan);
    }

    // ------------------------------------------------------------------
    // Núcleo: colocación con inserción en huecos
    // ------------------------------------------------------------------

    /**
     * @param baseDuration duraciones de la solución original, o {@code null} para recalcularlas todas
     * @return makespan; los ast/eft de cada tarea quedan en {@code taskAst} / {@code taskEft}
     */
    private double schedulePlan(List<PlanPair> plan, double[] baseDuration, Movement movement) {

        for (HostTimeline timeline : timelines)
            timeline.clear();
        Arrays.fill(taskEft, 0D);

        boolean fromScratch = baseDuration == null;
        if (!fromScratch)
            markAffectedTasks(plan, movement);

        double makespan = 0D;

        for (PlanPair pair : plan) {

            Task task = pair.task();
            Host host = pair.host();
            int taskIdx = taskIndexes.get(task.getName());
            int hostIdx = hostIndexes.get(host.getName());

            // Los padres ya están en hostByTask porque el plan es topológico
            hostByTask[taskIdx] = host;

            double duration = (fromScratch || affectedStamp[taskIdx] == currentStamp)
                    ? computeDuration(task, host)
                    : baseDuration[taskIdx];

            double ready = 0D;
            for (Task parent : task.getParents())
                ready = Math.max(ready, taskEft[taskIndexes.get(parent.getName())]);

            double ast = timelines[hostIdx].place(ready, duration);
            double eft = ast + duration;

            taskAst[taskIdx] = ast;
            taskEft[taskIdx] = eft;
            makespan = Math.max(makespan, eft);
        }

        return makespan;
    }

    /** Marca las tareas con host cambiado y sus hijos: son las únicas cuya duración cambia. */
    private void markAffectedTasks(List<PlanPair> plan, Movement movement) {

        if (currentStamp == Integer.MAX_VALUE) {
            Arrays.fill(affectedStamp, 0);
            currentStamp = 0;
        }
        currentStamp++;

        for (int pos : movement.changedHostPositions()) {
            affectedStamp[taskIndexes.get(plan.get(pos).task().getName())] = currentStamp;

            for (int childPos : NeighborUtils.getChildrenPositions(plan, pos))
                affectedStamp[taskIndexes.get(plan.get(childPos).task().getName())] = currentStamp;
        }
    }

    private FitnessInfo buildFitnessInfo(List<PlanPair> plan, double makespan) {

        List<TaskSchedule> schedule = new ArrayList<>(plan.size());
        for (PlanPair pair : plan) {
            int taskIdx = taskIndexes.get(pair.task().getName());
            schedule.add(new TaskSchedule(pair.task(), taskAst[taskIdx], taskEft[taskIdx], pair.host()));
        }

        // Con huecos, el orden de inicio ya no coincide con el orden del plan
        schedule.sort(Comparator.comparingDouble(TaskSchedule::ast));

        return new FitnessInfo(
                Map.of("makespan", makespan, "energy", 0.0), schedule, "active incremental evaluator");
    }

    // ------------------------------------------------------------------
    // Duraciones (misma fórmula que LocalsearchEvaluator)
    // ------------------------------------------------------------------

    /** Requiere que {@code hostByTask} esté relleno para la tarea y para todos sus padres. */
    private double computeDuration(Task task, Host host) {

        String name = task.getName();
        Map<String, Long> networkRow = networkMatrix.get(name);
        double diskSpeed = host.getDiskSpeed().doubleValue();

        double diskReadStagingTime = networkRow.get(name) / diskSpeed;

        double communicationsTime = 0D;
        for (Task parent : task.getParents()) {
            Host parentHost = hostByTask[taskIndexes.get(parent.getName())];
            communicationsTime += networkRow.get(parent.getName()).doubleValue() / findHostSpeed(host, parentHost);
        }

        double computationTime = computationMatrix.get(name).get(host.getName());
        double diskWriteTime = task.getOutput().getSizeInBits() / diskSpeed;

        return diskReadStagingTime + communicationsTime + computationTime + diskWriteTime;
    }

    private static long findHostSpeed(Host host, Host parentHost) {

        if (host.getName().equals(parentHost.getName()))
            return host.getDiskSpeed();

        long bandwidth = Math.min(host.getNetworkSpeed(), parentHost.getNetworkSpeed());
        return Math.min(bandwidth, parentHost.getDiskSpeed());
    }

    // ------------------------------------------------------------------
    // Línea temporal de un host: intervalos ocupados, ordenados y sin solapes
    // ------------------------------------------------------------------

    private static final class HostTimeline {

        private double[] starts = new double[16];
        private double[] ends = new double[16];
        private int size = 0;

        void clear() {
            size = 0;
        }

        /** Coloca una tarea en el primer hueco válido y devuelve su instante de inicio. */
        double place(double ready, double duration) {

            // Primer intervalo que termina después de 'ready' (los 'ends' están ordenados)
            int lo = 0;
            int hi = size;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (ends[mid] > ready) hi = mid;
                else lo = mid + 1;
            }

            int k = lo;
            double start = ready;
            while (k < size && start + duration > starts[k]) {
                start = Math.max(start, ends[k]);
                k++;
            }

            if (duration > 0D)
                insert(k, start, start + duration);

            return start;
        }

        private void insert(int k, double start, double end) {
            if (size == starts.length) {
                starts = Arrays.copyOf(starts, size * 2);
                ends = Arrays.copyOf(ends, size * 2);
            }
            System.arraycopy(starts, k, starts, k + 1, size - k);
            System.arraycopy(ends, k, ends, k + 1, size - k);
            starts[k] = start;
            ends[k] = end;
            size++;
        }
    }
}