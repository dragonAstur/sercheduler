package com.uniovi.sercheduler.localsearch.algorithms.localsearchcomponents;

import com.uniovi.sercheduler.jmetal.problem.SchedulingProblem;
import com.uniovi.sercheduler.localsearch.evaluator.IncrementalEvaluator;
import com.uniovi.sercheduler.localsearch.evaluator.SemiactiveLocalsearchEvaluator;
import com.uniovi.sercheduler.localsearch.evaluator.SemiactivePreparedEvaluation;
import com.uniovi.sercheduler.service.calculator.FitnessCalculator;

public class LocalSearchEvaluatorGeneratorSemiactive implements LocalSearchEvaluatorGenerator {

    private final SchedulingProblem problem;

    public LocalSearchEvaluatorGeneratorSemiactive(SchedulingProblem problem){
        this.problem = problem;
    }

    public IncrementalEvaluator<SemiactivePreparedEvaluation> createLocalSearchEvaluator(FitnessCalculator fitnessCalculator){

        return new SemiactiveLocalsearchEvaluator(fitnessCalculator.getComputationMatrix(), fitnessCalculator.getNetworkMatrix(), problem.getInstanceData());
    }

}
