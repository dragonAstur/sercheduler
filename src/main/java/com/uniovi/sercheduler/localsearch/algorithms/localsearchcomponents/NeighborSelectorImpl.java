package com.uniovi.sercheduler.localsearch.algorithms.localsearchcomponents;

import com.uniovi.sercheduler.jmetal.problem.SchedulePermutationSolution;
import com.uniovi.sercheduler.localsearch.evaluator.ActiveLocalsearchEvaluator;
import com.uniovi.sercheduler.localsearch.evaluator.IncrementalEvaluator;
import com.uniovi.sercheduler.localsearch.evaluator.SemiactiveLocalsearchEvaluator;
import com.uniovi.sercheduler.localsearch.evaluator.SemiactivePreparedEvaluation;
import com.uniovi.sercheduler.localsearch.observer.Observer;
import com.uniovi.sercheduler.localsearch.operator.GeneratedNeighbor;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public class NeighborSelectorImpl implements NeighborSelector {

    private int numberOfBetterNeighbors = 0;
    private double allNeighborsImprovingRatioSum = 0.0;
    private double betterNeighborsImprovingRatioSum = 0.0;
    private int numberOfGeneratedNeighbors = 0;

    public <P> Optional<GeneratedNeighbor> selectBestNeighborLazy(SchedulePermutationSolution actualSolution,
                                                              Stream<GeneratedNeighbor> neighbors, IncrementalEvaluator<P> evaluator,
                                                              AcceptanceCriterion acceptanceCriterion,
                                                              TerminationCriterion terminationCriterion, Observer observer) {
        // Custom criteria or evaluators may depend on the complete evaluated solution.
        AcceptanceCriterionImpl makespanCriterion = acceptanceCriterion.getClass() == AcceptanceCriterionImpl.class
                && supportsMakespanShortcut(evaluator)
                ? (AcceptanceCriterionImpl) acceptanceCriterion : null;

        P prepared = evaluator.prepare(actualSolution);

        return neighbors
                .takeWhile(neighbor -> !terminationCriterion.hasTimeExceeded())
                .filter(neighbor -> {

                    //observer.updateMakespanEvolution(actualSolution.getFitnessInfo().fitness().get("makespan"), counter.get());
                    observer.updateMemeticEvolution(actualSolution);

                    observer.incrementEvaluatedNeighbor();

                    if (makespanCriterion != null) {
                        double makespan = evaluator.computeMakespan(prepared, neighbor.generatedSolution().getPlan(), neighbor.movement());
                        if (!makespanCriterion.checkMakespanAcceptance(actualSolution.getFitnessInfo().fitness().get("makespan"), makespan))
                            return false;
                        evaluator.evaluate(actualSolution, neighbor.generatedSolution(), neighbor.movement());
                        return true;
                    }
                    evaluator.evaluate(actualSolution, neighbor.generatedSolution(), neighbor.movement());
                    return acceptanceCriterion.checkAcceptance(actualSolution, neighbor.generatedSolution());
                })
                .findFirst();   //this breaks laziness
    }

    private static boolean supportsMakespanShortcut(IncrementalEvaluator<?> evaluator) {
        Class<?> evaluatorClass = evaluator.getClass();
        return evaluatorClass == SemiactiveLocalsearchEvaluator.class
                || evaluatorClass == ActiveLocalsearchEvaluator.class;
    }

    public int getNumberOfGeneratedNeighbors(){
        return numberOfGeneratedNeighbors;
    }

    /**
     * Dada una solución y todos los vecinos que se han logrado generar aplicándole un esquema de vecindad,
     * se evalúan todos y se selecciona al mejor de todos, devolviéndolo.
     *
     * @param originalSolution la solución original sobre la que se han generado todos los vecinos
     * @param bestSolutionKnown la mejor solución que el algoritmo conozca en general, usada por si hubiese que
     *                          actualizar la evolución del makespan en esta ejecución
     * @param neighborsList la lista de vecinos de la solución original
     * @param evaluator el evaluador que determina el fitness de cada solución
     * @param observer un observer para registrar métricas del algoritmo
     * @param terminationCriterion el criterio de parada
     * @return el mejor que vecino que mejore a su vez la solución actual
     */
    public SchedulePermutationSolution selectBestNeighborGlobalAndUpdateObserver(SchedulePermutationSolution originalSolution,
                                                                                 SchedulePermutationSolution bestSolutionKnown,
                                                                List<GeneratedNeighbor> neighborsList,
                                                                SemiactiveLocalsearchEvaluator evaluator,
                                                                TerminationCriterion terminationCriterion,
                                                                Observer observer){

        SchedulePermutationSolution bestSolution = selectBestNeighborGlobal(originalSolution, bestSolutionKnown, neighborsList, evaluator,
                terminationCriterion, observer);

        updateObserverMetrics(observer);

        return bestSolution;
    }

    public SchedulePermutationSolution selectBestNeighborGlobal(SchedulePermutationSolution originalSolution,
                                                                SchedulePermutationSolution bestSolutionKnown,
                                                                List<GeneratedNeighbor> neighborsList,
                                                                IncrementalEvaluator evaluator,
                                                                TerminationCriterion terminationCriterion,
                                                                Observer observer){

        SchedulePermutationSolution bestSolution = originalSolution;
        double originalMakespan = originalSolution.getFitnessInfo().fitness().get("makespan");
        double bestMakespan = originalMakespan;
        double neighborMakespan;
        SchedulePermutationSolution neighborSolution;

        double bestMakespanKnown = bestSolutionKnown.getFitnessInfo().fitness().get("makespan");

        double neighborImprovingRatio;

        this.numberOfGeneratedNeighbors += neighborsList.size();

        for(GeneratedNeighbor neighbor : neighborsList){

            //update evolution
            observer.updateLSAEvolution(Math.min(bestMakespan, bestMakespanKnown), this.numberOfGeneratedNeighbors);

            neighborSolution = neighbor.generatedSolution();
            evaluator.evaluate(originalSolution, neighborSolution, neighbor.movement());
            neighborMakespan = neighborSolution.getFitnessInfo().fitness().get("makespan");

            neighborImprovingRatio = (originalMakespan - neighborMakespan) / originalMakespan * 100;
            this.allNeighborsImprovingRatioSum += neighborImprovingRatio;

            if(neighborMakespan < originalMakespan){
                this.numberOfBetterNeighbors++;
                this.betterNeighborsImprovingRatioSum += neighborImprovingRatio;

                if(bestMakespan > neighborMakespan){
                    bestMakespan = neighborMakespan;
                    bestSolution = neighborSolution;
                }
            }

            //update evolution
            observer.updateLSAEvolution(Math.min(bestMakespan, bestMakespanKnown), this.numberOfGeneratedNeighbors);

            if(terminationCriterion.hasTimeExceeded())
                break;

        }

        return bestSolution;
    }

    public void updateObserverMetrics(Observer observer){
        observer.setBetterNeighborsRatio(this.numberOfBetterNeighbors * 1.00 / this.numberOfGeneratedNeighbors);
        observer.setAllNeighborsImprovingRatio(allNeighborsImprovingRatioSum / this.numberOfGeneratedNeighbors );

        if(this.numberOfBetterNeighbors > 0)
            observer.setBetterNeighborsImprovingRatio( this.betterNeighborsImprovingRatioSum / this.numberOfBetterNeighbors );
        else
            observer.setBetterNeighborsImprovingRatio( 0.0 );

        observer.setNumberOfGeneratedNeighbors(this.numberOfGeneratedNeighbors);
    }


}
