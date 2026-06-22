// Copyright (c) 2024 Jingdong Inc.
// Author: Sheng Pang <pangsheng1@jd.com>

package com.jd.gie.content.recall.basic.operator.utils;

import java.util.Map;
import java.util.TreeMap;

/**
 * A class that adjusts values based on predefined ranges.
 */
public class RangeBasedEnhancer {

    private final TreeMap<Double, Double> scoreBoostMap;

    private final double defaultWeight;

    private final double minBound;

    private final double maxBound;

    /**
     * Constructs a RangeBasedAdjuster with the specified parameters.
     * @param authorScoreBoostMap a map of score ranges to boost weights
     * @param defaultWeight the default weight to use when no range matches
     * @param rangeSepString the string used to separate lower and upper bounds in range
     * strings
     */
    public RangeBasedEnhancer(Map<String, Double> authorScoreBoostMap, double defaultWeight, String rangeSepString) {
        this.scoreBoostMap = new TreeMap<>();
        this.defaultWeight = defaultWeight;
        double minTemp = Double.MAX_VALUE;
        double maxTemp = Double.MIN_VALUE;
        for (Map.Entry<String, Double> entry : authorScoreBoostMap.entrySet()) {
            String rangeString = entry.getKey();
            double weight = entry.getValue();
            String[] range = rangeString.split(rangeSepString);
            if (range.length != 2) {
                throw new IllegalArgumentException("Invalid range format: " + rangeString);
            }
            try {
                double lowerBound = Double.parseDouble(range[0]);
                double upperBound = Double.parseDouble(range[1]);
                minTemp = Math.min(minTemp, lowerBound);
                maxTemp = Math.max(maxTemp, upperBound);
                scoreBoostMap.put(lowerBound, weight);
            }
            catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid number format in range: " + rangeString, e);
            }
        }
        this.minBound = minTemp;
        this.maxBound = maxTemp;
    }

    /**
     * Gets the boost weight for a given score.
     * @param score the score to get the boost weight for
     * @return the boost weight for the given score
     */
    public double getBoostWeight(double score) {
        if (score > maxBound || score < minBound) {
            return defaultWeight;
        }
        Map.Entry<Double, Double> entry = scoreBoostMap.floorEntry(score);
        return entry != null ? entry.getValue() : defaultWeight;
    }

}