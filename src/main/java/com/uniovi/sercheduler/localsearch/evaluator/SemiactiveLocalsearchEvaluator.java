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

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public class SemiactiveLocalsearchEvaluator implements IncrementalEvaluator<SemiactivePreparedEvaluation> {

    private final Map<String, Map<String, Double>> computationMatrix;
    private final Map<String, Map<String, Long>> networkMatrix;

    private final InstanceData instanceData;

    private final Map<String, Double> availableBuffer;
    private final Map<String, TaskSchedule> scheduleBuffer;

    public SemiactiveLocalsearchEvaluator(Map<String, Map<String, Double>> computationMatrix, Map<String, Map<String, Long>> networkMatrix, InstanceData instanceData) {
        this.computationMatrix = Map.copyOf(computationMatrix);
        this.networkMatrix = Map.copyOf(networkMatrix);
        this.instanceData = instanceData;

        this.availableBuffer =
                new HashMap<>(instanceData.hosts().size());

        this.scheduleBuffer =
                new HashMap<>(instanceData.workflow().size());
    }

    // ------------------------------------------------------------------
    // API de IncrementalEvaluator
    // ------------------------------------------------------------------

    @Override
    public SemiactivePreparedEvaluation prepare(SchedulePermutationSolution originalSolution) {
        if (originalSolution.getFitnessInfo() == null)
            throw new IllegalArgumentException("The solution must have been evaluated first.");
        return new SemiactivePreparedEvaluation(obtainOriginalSchedule(originalSolution), instanceData);
    }

    @Override
    public void evaluate(SemiactivePreparedEvaluation prepared,
                         SchedulePermutationSolution generatedSolution, Movement movement) {

        List<PlanPair> plan = generatedSolution.getPlan();

        // El schedule original es compartido entre todos los vecinos: no se modifica,
        // todos los cambios van a 'overrides'.
        prepared.overrides.clear();
        int[] changedHostPositions = movement.changedHostPositions();
        if (changedHostPositions.length != 0)
            updateOriginalScheduleDurations(prepared.originalSchedule, prepared.overrides, plan, changedHostPositions);

        FitnessInfo newFitnessInfo = computeNewFitnessInfo(
                prepared.originalSchedule, prepared.overrides, plan, movement.getFirstChangePosition());

        generatedSolution.setFitnessInfo(
                newFitnessInfo
        );

        //TODO: generalizar a más objetivos
        generatedSolution.objectives()[0] = newFitnessInfo.fitness().get("makespan");
        generatedSolution.objectives()[1] = newFitnessInfo.fitness().get("energy");
    }

    @Override
    public double computeMakespan(SemiactivePreparedEvaluation prepared, List<PlanPair> plan, Movement movement) {
        prepared.overrides.clear();
        int[] changedHostPositions = movement.changedHostPositions();
        if (changedHostPositions.length != 0)
            updateOriginalScheduleDurations(prepared.originalSchedule, prepared.overrides, plan, changedHostPositions);

        Arrays.fill(prepared.taskEndTimes, 0D);
        Arrays.fill(prepared.hostAvailable, 0D);
        double makespan = 0D;

        for (int i = 0; i < plan.size(); i++) {
            Task task = plan.get(i).task();
            Host host = plan.get(i).host();
            TaskSchedule original = originalTaskSchedule(prepared.originalSchedule, prepared.overrides, task.getName());
            int taskIndex = prepared.taskIndexes.get(task.getName());
            int hostIndex = prepared.hostIndexes.get(host.getName());
            double eft;

            if (i >= movement.getFirstChangePosition()) {
                double parentsMaxEft = 0D;
                for (Task parent : task.getParents()) {
                    parentsMaxEft = Math.max(parentsMaxEft,
                            prepared.taskEndTimes[prepared.taskIndexes.get(parent.getName())]);
                }
                double ast = Math.max(prepared.hostAvailable[hostIndex], parentsMaxEft);
                eft = ast + (original.eft() - original.ast());
            } else {
                eft = original.eft();
            }

            prepared.taskEndTimes[taskIndex] = eft;
            prepared.hostAvailable[hostIndex] = eft;
            makespan = Math.max(makespan, eft);
        }
        return makespan;
    }

    // ------------------------------------------------------------------
    // Versiones de tres argumentos: delegan en las que usan 'prepared'.
    // Se pueden borrar cuando IncrementalEvaluator las ofrezca como default.
    // ------------------------------------------------------------------

    @Override
    public void evaluate(SchedulePermutationSolution originalSolution, SchedulePermutationSolution generatedSolution, Movement movement) {
        evaluate(prepare(originalSolution), generatedSolution, movement);
    }

    @Override
    public double computeMakespanEnhancement(
            SchedulePermutationSolution originalSolution,
            SchedulePermutationSolution generatedSolution,
            Movement movement) {

        SemiactivePreparedEvaluation prepared = prepare(originalSolution);

        return originalSolution.getFitnessInfo()
                .fitness()
                .get("makespan")
                - computeMakespan(prepared, generatedSolution.getPlan(), movement);
    }

    // ------------------------------------------------------------------
    // Internos
    // ------------------------------------------------------------------

    private static TaskSchedule originalTaskSchedule(Map<String, TaskSchedule> originalSchedule,
                                                     Map<String, TaskSchedule> overrides, String taskName) {
        return overrides.getOrDefault(taskName, originalSchedule.get(taskName));
    }

    private void updateOriginalScheduleDurations(Map<String, TaskSchedule> originalSchedule,
                                                 Map<String, TaskSchedule> overrides,
                                                 List<PlanPair> plan, int[] changedHostPositions) {

        for(int taskPos : changedHostPositions){

            Task task = plan.get(taskPos).task();

            int[] taskParentsPos = NeighborUtils.getParentsPositions(plan, taskPos);

            double newEft = originalTaskSchedule(originalSchedule, overrides, task.getName()).ast()
                    + computeDurationOfATask(plan, taskPos, taskParentsPos);

            TaskSchedule originalTaskSchedule = originalTaskSchedule(originalSchedule, overrides, task.getName());

            overrides.put(task.getName(),
                    new TaskSchedule(originalTaskSchedule.task(), originalTaskSchedule.ast(), newEft, originalTaskSchedule.host()));

            //Updating children communications with this task
            for(int childPos : NeighborUtils.getChildrenPositions(plan, taskPos)){

                Task childTask = plan.get(childPos).task();

                TaskSchedule originalChildTaskSchedule = originalTaskSchedule(originalSchedule, overrides, childTask.getName());

                double oldCommunicationTime = computeCommunicationTime(originalChildTaskSchedule.task(), originalChildTaskSchedule.host(),
                        originalTaskSchedule.task(), originalTaskSchedule.host());

                double newCommunicationTime = computeCommunicationTime(plan.get(childPos).task(), plan.get(childPos).host(),
                        plan.get(taskPos).task(), plan.get(taskPos).host());


                double newChildEft = originalChildTaskSchedule.eft() - oldCommunicationTime + newCommunicationTime;

                overrides.put(childTask.getName(),
                        new TaskSchedule(originalChildTaskSchedule.task(), originalChildTaskSchedule.ast(), newChildEft, originalChildTaskSchedule.host()));
            }
        }
    }

    private double computeCommunicationTime(Task childTask, Host childHost, Task parentTask, Host parentHost){

        double slowestSpeed = findHostSpeed(childHost, parentHost);

        return networkMatrix.get(childTask.getName()).get(parentTask.getName()) / slowestSpeed;

    }


    private static Map<String, TaskSchedule> obtainOriginalSchedule(SchedulePermutationSolution originalSolution) {
        return originalSolution.getFitnessInfo()
                .schedule()
                .stream()
                .collect(Collectors.toMap(
                        ts -> ts.task().getName(),
                        Function.identity()
                ));
    }

    private FitnessInfo computeNewFitnessInfo(Map<String, TaskSchedule> originalSchedule,
                                              Map<String, TaskSchedule> overrides,
                                              List<PlanPair> newPlan, int firstChangePosition){

        double newMakespan = 0D;

        availableBuffer.clear();
        scheduleBuffer.clear();

        Map<String, Double> available = availableBuffer;
        Map<String, TaskSchedule> newSchedule = scheduleBuffer;

        for(int i = 0; i < newPlan.size(); i ++){

            Task t = newPlan.get(i).task();
            Host h = newPlan.get(i).host();

            // Tiene en cuenta las duraciones actualizadas por el movimiento (overrides)
            TaskSchedule original = originalTaskSchedule(originalSchedule, overrides, t.getName());

            if(i >= firstChangePosition){

                double duration = original.eft() - original.ast();

                double readyHost = available.getOrDefault(h.getName(), 0D);
                double parentsMaxEft = computeParentsMaxEft(newSchedule, t);

                double newAst = Math.max(readyHost, parentsMaxEft);
                double newEft = newAst + duration;

                available.put(h.getName(), newEft);
                newSchedule.put(t.getName(), new TaskSchedule(t, newAst, newEft, h));

                newMakespan = Math.max(newMakespan, newEft);

            } else {
                available.put(h.getName(), original.eft());
                newSchedule.put(t.getName(), new TaskSchedule(t, original.ast(), original.eft(), h));

                newMakespan = Math.max(newMakespan, original.eft());
            }

        }

        var newOrderedSchedule =
                newSchedule.values().stream().sorted(Comparator.comparing(TaskSchedule::ast)).toList();

        return new FitnessInfo(
                Map.of("makespan", newMakespan, "energy", 0.0), newOrderedSchedule, "incremental evaluator");
    }

    //Puede que este nuevo cambio sea muy importante, se pasó de O(N^2) a O(E)
    private double computeParentsMaxEft(
            Map<String, TaskSchedule> newSchedule,
            Task task) {

        double max = 0;

        for (Task parent : task.getParents()) {

            TaskSchedule parentSchedule =
                    newSchedule.get(parent.getName());

            if(parentSchedule != null) {
                max = Math.max(max, parentSchedule.eft());
            }
        }

        return max;
    }


    private double computeDurationOfATask(List<PlanPair> plan, int position, int[] parentsPositions) {

        Task task = plan.get(position).task();
        Host host = plan.get(position).host();

        double diskReadStagingTime =
                networkMatrix.get(task.getName()).get(task.getName()) / host.getDiskSpeed().doubleValue();
        double taskCommunicationsTime = computeParentsCommunicationsDuration(plan, position, parentsPositions);
        double computationTime = computationMatrix.get(task.getName()).get(host.getName());
        double diskWriteTime = task.getOutput().getSizeInBits() / host.getDiskSpeed().doubleValue();

        return diskReadStagingTime + taskCommunicationsTime + computationTime + diskWriteTime;
    }

    private double computeParentsCommunicationsDuration(List<PlanPair> plan, int position, int[] parentsPositions){

        double parentsCommunicationsDuration = 0D;

        for (int parentsPosition : parentsPositions) {

            var slowestSpeed = findHostSpeed(plan.get(position).host(), plan.get(parentsPosition).host());

            parentsCommunicationsDuration +=
                    networkMatrix.get(plan.get(position).task().getName()).get(plan.get(parentsPosition).task().getName()) / slowestSpeed.doubleValue();
        }

        return parentsCommunicationsDuration;
    }

    private Long findHostSpeed(Host host, Host parentHost) {

        if (host.getName().equals(parentHost.getName())) {
            return host.getDiskSpeed();
        }

        var bandwidth = Math.min(host.getNetworkSpeed(), parentHost.getNetworkSpeed());

        return Math.min(bandwidth, parentHost.getDiskSpeed());
    }
}