package com.uniovi.sercheduler.service.calculator;

import com.uniovi.sercheduler.dto.InstanceData;
import com.uniovi.sercheduler.dto.analysis.MultiResult;
import com.uniovi.sercheduler.jmetal.problem.SchedulePermutationSolution;
import com.uniovi.sercheduler.service.FitnessInfo;
import com.uniovi.sercheduler.service.TaskCosts;
import com.uniovi.sercheduler.service.TaskSchedule;
import com.uniovi.sercheduler.service.core.SchedulingHelper;
import com.uniovi.sercheduler.service.support.ScheduleGap;

import java.util.*;

/** Implementation for calculating the makespan using DNC model. */
public class FitnessCalculatorSimple extends FitnessCalculator {

  private final ArrayList<MultiResult> evaluationsHistory;


  public FitnessCalculatorSimple(InstanceData instanceData, ArrayList<MultiResult> evaluationsHistory) {
    super(instanceData);
    this.evaluationsHistory = evaluationsHistory;
  }

  public FitnessCalculatorSimple(InstanceData instanceData) {
    super(instanceData);
    this.evaluationsHistory = new ArrayList<>();
  }

  /**
   * Calculates the makespan of a given schedule.
   *
   * @param solution
   * @return The value of the makespan.
   */
  @Override
  public FitnessInfo calculateFitness(SchedulePermutationSolution solution) {
    var plan = solution.getPlan();

    double makespan = 0D;
    double energyActive = 0D;

    var availableSemiactive = isActive() ? null : new HashMap<String, Double>(instanceData.hosts().size());
    var availableActive = isActive() ? new HashMap<String, List<ScheduleGap>>(instanceData.hosts().size()) : null;
    var schedule = new HashMap<String, TaskSchedule>(instanceData.workflow().size());

    for (var schedulePair : plan) {
      var taskName = schedulePair.task().getName();
      var hostName = schedulePair.host().getName();

      TaskCosts taskCosts;

      if(isActive()){

        taskCosts = SchedulingHelper.calculateEftActive2(
                schedulePair.task(),
                schedulePair.host(),
                schedule,
                availableActive,
                computationMatrix,
                networkMatrix
        );

        // Update available gaps after inserting the task
        SchedulingHelper.updateAvailableGaps(
                availableActive,
                hostName,
                taskCosts.ast(),
                taskCosts.eft()
        );

      } else {
        taskCosts =
                calculateEftSemiActive(schedulePair.task(), schedulePair.host(), schedule, availableSemiactive);

        availableSemiactive.put(hostName, taskCosts.eft());
      }

      schedule.put(
          taskName,
          new TaskSchedule(
              schedulePair.task(), taskCosts.ast(), taskCosts.eft(), schedulePair.host()));

      makespan = Math.max(taskCosts.eft(), makespan);

      energyActive += (taskCosts.eft() - taskCosts.ast()) * schedulePair.host().getEnergyCost();
    }

    var orderedSchedule =
        schedule.values().stream().sorted(Comparator.comparing(TaskSchedule::ast)).toList();

    // We need to calculate the standby energy of each host
    double energyStandBy = 0;
    for (var host : instanceData.hosts().values()) {
      energyStandBy += host.getEnergyCostStandBy() * makespan;
    }

    double energy = energyActive + energyStandBy;
//    evaluationsHistory.add(
//            new MultiResult(
//                    makespan,
//                    energy,
//                    fitnessName(),
//                    "any"));

    return new FitnessInfo(
        Map.of("makespan", makespan, "energy", energy), orderedSchedule, fitnessName());
  }

  @Override
  public String fitnessName() {
    return "simple";
  }

  public ArrayList<MultiResult> getEvaluationsHistory() {
    return evaluationsHistory;
  }
}
