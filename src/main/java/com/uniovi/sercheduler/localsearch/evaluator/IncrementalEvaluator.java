package com.uniovi.sercheduler.localsearch.evaluator;

import com.uniovi.sercheduler.jmetal.problem.SchedulePermutationSolution;
import com.uniovi.sercheduler.localsearch.movement.Movement;
import com.uniovi.sercheduler.service.PlanPair;

import java.util.List;

public interface IncrementalEvaluator<P> {

    double computeMakespan(P prepared, List<PlanPair> plan, Movement movement);

    void evaluate(SchedulePermutationSolution originalSolution, SchedulePermutationSolution generatedSolution, Movement movement);

    void evaluate(P prepared, SchedulePermutationSolution generatedSolution,
            Movement movement);

    double computeMakespanEnhancement(SchedulePermutationSolution originalSolution,
                                      SchedulePermutationSolution generatedSolution,
                                      Movement movement);

    P prepare(SchedulePermutationSolution originalSolution);

}
