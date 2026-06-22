package com.jd.gie.content.recall.basic.model;

import lombok.Getter;

import java.util.Objects;
import java.util.Set;

@Getter
public enum CompareOperationEnum {

    EQUAL("=") {
        @Override
        public boolean eval(Object left, Object right) {
            if (left == null && right == null) {
                return true;
            }
            if (left == null || right == null) {
                return false;
            }
            Object convertedLeft = convertValue(left, right);
            return Objects.equals(convertedLeft, right);
        }
    },
    GREATER_THAN(">") {
        @Override
        public boolean eval(Object left, Object right) {
            if (left == null || right == null) {
                return false;
            }
            Object convertedLeft = convertValue(left, right);
            return compareValues(convertedLeft, right) > 0;
        }
    },
    LESS_THAN("<") {
        @Override
        public boolean eval(Object left, Object right) {
            if (left == null || right == null) {
                return false;
            }
            Object convertedLeft = convertValue(left, right);
            return compareValues(convertedLeft, right) < 0;
        }
    },
    GREATER_EQUAL(">=") {
        @Override
        public boolean eval(Object left, Object right) {
            if (left == null && right == null) {
                return true;
            }
            if (left == null || right == null) {
                return false;
            }
            Object convertedLeft = convertValue(left, right);
            int comparison = compareValues(convertedLeft, right);
            return comparison > 0 || comparison == 0;
        }
    },
    LESS_EQUAL("<=") {
        @Override
        public boolean eval(Object left, Object right) {
            if (left == null && right == null) {
                return true;
            }
            if (left == null || right == null) {
                return false;
            }
            Object convertedLeft = convertValue(left, right);
            int comparison = compareValues(convertedLeft, right);
            return comparison < 0 || comparison == 0;
        }
    },
    NOT_NULL("not_null") {
        @Override
        public boolean eval(Object left, Object right) {
            // 对于非空检查，我们只关心left对象是否非空
            // right参数可以忽略
            return left != null;
        }
    },
    IN("IN") {
        @Override
        public boolean eval(Object left, Object right) {
            if (left == null || right == null) {
                return false;
            }
            if (!(right instanceof Set<?>)) {
                return false;
            }
            return setContainsValue(left, (Set<?>) right);
        }

    },

    NOT_IN("NOT_IN") {
        @Override
        public boolean eval(Object left, Object right) {
            if (right == null) {
                return true;
            }
            return !IN.eval(left, right);
        }

    };

    private final String symbol;

    CompareOperationEnum(String symbol) {
        this.symbol = symbol;
    }

    public abstract boolean eval(Object left, Object right);

    public static CompareOperationEnum fromSymbol(String symbol) {
        for (CompareOperationEnum op : values()) {
            if (op.symbol.equals(symbol)) {
                return op;
            }
        }
        throw new IllegalArgumentException("Unknown compare operation: " + symbol);
    }

    /**
     * 根据right的类型对left进行转换
     * @param left 左侧值
     * @param right 右侧值（作为类型参考）
     * @return 转换后的左侧值
     */
    private static Object convertValue(Object left, Object right) {
        if (left == null) {
            return null;
        }

        // 如果类型相同，直接返回
        if (left.getClass().equals(right.getClass())) {
            return left;
        }

        // 根据right的类型对left进行转换
        if (right instanceof Number) {
            if (left instanceof String) {
                String leftStr = (String) left;
                if (leftStr.contains(".") || right instanceof Double || right instanceof Float) {
                    try {
                        return Double.parseDouble(leftStr);
                    }
                    catch (NumberFormatException e) {
                        // 如果无法转换为数字，返回原值
                        return left;
                    }
                }
                else if (right instanceof Integer) {
                    try {
                        return Integer.parseInt(leftStr);
                    }
                    catch (NumberFormatException e) {
                        return left;
                    }
                }
                else {
                    try {
                        return Long.parseLong(leftStr);
                    }
                    catch (NumberFormatException e) {
                        // 如果无法转换为数字，返回原值
                        return left;
                    }
                }
            }
            else if (right instanceof Double || right instanceof Float) {
                if (left instanceof Integer) {
                    return ((Integer) left).doubleValue();
                }
                else if (left instanceof Long) {
                    return ((Long) left).doubleValue();
                }
                else if (left instanceof Short) {
                    return ((Short) left).doubleValue();
                }
                else if (left instanceof Byte) {
                    return ((Byte) left).doubleValue();
                }
            }
            else if (right instanceof Long) {
                if (left instanceof Integer) {
                    return ((Integer) left).longValue();
                }
                else if (left instanceof Short) {
                    return ((Short) left).longValue();
                }
                else if (left instanceof Byte) {
                    return ((Byte) left).longValue();
                }
            }
            else if (right instanceof Integer) {
                if (left instanceof Long) {
                    return ((Long) left).intValue();
                }
                else if (left instanceof Short) {
                    return ((Short) left).intValue();
                }
                else if (left instanceof Byte) {
                    return ((Byte) left).intValue();
                }
            }
        }
        else if (right instanceof String) {
            if (left instanceof Number) {
                return left.toString();
            }
        }
        else if (right instanceof Boolean) {
            if (left instanceof String) {
                return Boolean.parseBoolean((String) left);
            }
            else if (left instanceof Number) {
                return ((Number) left).doubleValue() != 0.0;
            }
        }

        return left;
    }

    /**
     * 比较两个值
     * @param left 左侧值
     * @param right 右侧值
     * @return 比较结果：> 0 表示left > right，< 0 表示left < right，= 0 表示left = right
     */
    private static int compareValues(Object left, Object right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return -1;
        }
        if (right == null) {
            return 1;
        }

        if (left.getClass().equals(right.getClass()) && left instanceof Comparable) {
            try {
                @SuppressWarnings("unchecked")
                Comparable<Object> leftComparable = (Comparable<Object>) left;
                return leftComparable.compareTo(right);
            }
            catch (ClassCastException e) {
                // 如果类型转换失败，转换为字符串比较
                return left.toString().compareTo(right.toString());
            }
        }

        if (left instanceof Number && right instanceof Number) {
            double leftVal = ((Number) left).doubleValue();
            double rightVal = ((Number) right).doubleValue();
            return Double.compare(leftVal, rightVal);
        }

        return left.toString().compareTo(right.toString());
    }

    private static boolean setContainsValue(Object left, Set<?> candidates) {
        if (candidates.isEmpty()) {
            return false;
        }
        if (candidates.contains(left)) {
            return true;
        }
        if (!(left instanceof String) && candidates.contains(left.toString())) {
            return true;
        }
        if (isStringSet(candidates)) {
            return false;
        }
        for (Object candidate : candidates) {
            Object convertedLeft = convertValue(left, candidate);
            if (Objects.equals(convertedLeft, candidate)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isStringSet(Set<?> candidates) {
        for (Object candidate : candidates) {
            return candidate instanceof String;
        }
        return false;
    }

}
