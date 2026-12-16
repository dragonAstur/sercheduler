package com.uniovi.sercheduler.localsearch.algorithms.localsearchcomponents;

import com.uniovi.sercheduler.jmetal.problem.SchedulingProblem;
import com.uniovi.sercheduler.localsearch.evaluator.SemiactiveLocalsearchEvaluator;
import com.uniovi.sercheduler.service.calculator.FitnessCalculator;

public class LocalSearchEvaluatorGeneratorImpl implements LocalSearchEvaluatorGenerator {

    private final SchedulingProblem problem;

    public LocalSearchEvaluatorGeneratorImpl(SchedulingProblem problem){
        this.problem = problem;
    }

    public SemiactiveLocalsearchEvaluator createLocalSearchEvaluator(FitnessCalculator fitnessCalculator){

        return new SemiactiveLocalsearchEvaluator(fitnessCalculator.getComputationMatrix(), fitnessCalculator.getNetworkMatrix(), problem.getInstanceData());
    }

}
