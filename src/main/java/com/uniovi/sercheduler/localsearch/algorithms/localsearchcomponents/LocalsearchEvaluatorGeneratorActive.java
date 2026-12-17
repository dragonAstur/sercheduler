package com.uniovi.sercheduler.localsearch.algorithms.localsearchcomponents;

import com.uniovi.sercheduler.jmetal.problem.SchedulingProblem;
import com.uniovi.sercheduler.localsearch.evaluator.ActiveLocalsearchEvaluator;
import com.uniovi.sercheduler.localsearch.evaluator.ActivePreparedEvaluation;
import com.uniovi.sercheduler.localsearch.evaluator.IncrementalEvaluator;
import com.uniovi.sercheduler.service.calculator.FitnessCalculator;

public class LocalsearchEvaluatorGeneratorActive implements LocalSearchEvaluatorGenerator{

    private final SchedulingProblem problem;

    public LocalsearchEvaluatorGeneratorActive(SchedulingProblem problem){this.problem = problem;}

    @Override
    public IncrementalEvaluator<ActivePreparedEvaluation> createLocalSearchEvaluator(FitnessCalculator fitnessCalculator) {
        return new ActiveLocalsearchEvaluator(fitnessCalculator.getComputationMatrix(), fitnessCalculator.getNetworkMatrix(), problem.getInstanceData());
    }
}
