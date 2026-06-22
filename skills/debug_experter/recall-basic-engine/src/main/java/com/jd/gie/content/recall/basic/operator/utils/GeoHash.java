package com.jd.gie.content.recall.basic.operator.utils;

public class GeoHash {

    private static final String BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz";

    private static final int[] BITS = { 16, 8, 4, 2, 1 };

    public String encode(double latitude, double longitude, int precision) {
        double[] latInterval = { -90.0, 90.0 };
        double[] lonInterval = { -180.0, 180.0 };
        StringBuilder geohash = new StringBuilder();
        boolean isEven = true;
        int bit = 0;
        int ch = 0;

        while (geohash.length() < precision) {
            double mid;
            if (isEven) {
                mid = (lonInterval[0] + lonInterval[1]) / 2;
                if (longitude > mid) {
                    ch |= BITS[bit];
                    lonInterval[0] = mid;
                }
                else {
                    lonInterval[1] = mid;
                }
            }
            else {
                mid = (latInterval[0] + latInterval[1]) / 2;
                if (latitude > mid) {
                    ch |= BITS[bit];
                    latInterval[0] = mid;
                }
                else {
                    latInterval[1] = mid;
                }
            }

            isEven = !isEven;

            if (bit < 4) {
                bit++;
            }
            else {
                geohash.append(BASE32.charAt(ch));
                bit = 0;
                ch = 0;
            }
        }
        return geohash.toString();
    }

    public double[][] decode(String geohash) {
        double[] latInterval = { -90.0, 90.0 };
        double[] lonInterval = { -180.0, 180.0 };
        boolean isEven = true;

        for (int i = 0; i < geohash.length(); i++) {
            char c = geohash.charAt(i);
            int cd = BASE32.indexOf(c);

            for (int j = 0; j < 5; j++) {
                int mask = BITS[j];
                if (isEven) {
                    double mid = (lonInterval[0] + lonInterval[1]) / 2;
                    if ((cd & mask) != 0) {
                        lonInterval[0] = mid;
                    }
                    else {
                        lonInterval[1] = mid;
                    }
                }
                else {
                    double mid = (latInterval[0] + latInterval[1]) / 2;
                    if ((cd & mask) != 0) {
                        latInterval[0] = mid;
                    }
                    else {
                        latInterval[1] = mid;
                    }
                }
                isEven = !isEven;
            }
        }
        return new double[][] { latInterval, lonInterval };
    }

}
