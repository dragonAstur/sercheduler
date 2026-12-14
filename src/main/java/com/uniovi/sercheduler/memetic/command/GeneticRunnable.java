package com.uniovi.sercheduler.memetic.command;


import static com.uniovi.sercheduler.memetic.command.GeneticCommand.executeGenetic;

public class GeneticRunnable {

    public static final String WORKFLOWS_PATH = "experiments/pelayo/1/workflows/";
    public static final String HOSTS_PATH = "experiments/pelayo/1/hosts/";
    public static String TYPE = "scenario1";
    public static Long LIMIT_TIME = 1800000L;
    public static Long SEED = 0L;
    public static String EXPERIMENT_PATH = "experiments/pelayo/1";
    public static String EXPERIMENT_CONFIG = "experiments/pelayo/1/experimentConfig.json";
    public static final long PERIODIC_TIME = 180000;
    public static final String FILE_NAME = "experiment";
    public static final int POPULATION_SIZE = 100;
    public static final boolean ACTIVE = false;

    public static void main(String[] args) {

        executeGenetic(WORKFLOWS_PATH, HOSTS_PATH, TYPE, LIMIT_TIME, SEED, EXPERIMENT_PATH, EXPERIMENT_CONFIG,
                PERIODIC_TIME, FILE_NAME, POPULATION_SIZE, ACTIVE);

    }
}
