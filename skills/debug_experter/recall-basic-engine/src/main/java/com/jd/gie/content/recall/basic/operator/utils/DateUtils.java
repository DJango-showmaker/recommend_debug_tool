package com.jd.gie.content.recall.basic.operator.utils;

import java.util.Calendar;

public class DateUtils {

    /*
     * N天前开始时间 1 == 昨天 2 == 前天 3 == 以此类推
     */
    public static long NumberOfDaysStartUnixTime(int NumberOfDays) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH) - NumberOfDays, 0, 0, 0);
        long yesterdayStart = calendar.getTimeInMillis();
        return yesterdayStart;
    }

}
