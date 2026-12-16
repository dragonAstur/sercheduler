package com.uniovi.sercheduler.localsearch.evaluator;

/** Información reutilizable entre todos los vecinos de una misma solución original. */
public final class ActivePreparedEvaluation {
    final double[] baseDuration;
    final double originalMakespan;

    ActivePreparedEvaluation(double[] baseDuration, double originalMakespan) {
        this.baseDuration = baseDuration;
        this.originalMakespan = originalMakespan;
    }
}