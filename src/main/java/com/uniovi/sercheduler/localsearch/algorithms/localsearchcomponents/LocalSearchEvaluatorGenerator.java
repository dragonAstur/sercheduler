package com.uniovi.sercheduler.localsearch.algorithms.localsearchcomponents;

import com.uniovi.sercheduler.localsearch.evaluator.SemiactiveLocalsearchEvaluator;
import com.uniovi.sercheduler.service.calculator.FitnessCalculator;

public interface LocalSearchEvaluatorGenerator {

    SemiactiveLocalsearchEvaluator createLocalSearchEvaluator(FitnessCalculator fitnessCalculator);
}
