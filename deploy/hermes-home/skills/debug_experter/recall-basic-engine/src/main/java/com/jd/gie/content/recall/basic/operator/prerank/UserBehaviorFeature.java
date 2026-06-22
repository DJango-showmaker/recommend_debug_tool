package com.jd.gie.content.recall.basic.operator.prerank;

import com.jd.gie.framework.common.model.features.UserFeature;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * @author hanxiaotao
 * @since 2025-03-10 星期一 20:21
 */
public class UserBehaviorFeature {

    public static List<UserFeature> skuOrder = new ArrayList<>(
            Arrays.asList(UserFeature.user_order_sku_seq_m10, UserFeature.user_order_sku_1d_seq));

    public static List<UserFeature> cid3Order = new ArrayList<>(
            Arrays.asList(UserFeature.user_order_c3_seq_m10, UserFeature.user_order_cid3_1d_seq));

    public static List<UserFeature> skuView = new ArrayList<>(
            Arrays.asList(UserFeature.user_view_sku_seq_m10, UserFeature.user_browse_sku_1d_seq));

    public static List<UserFeature> cid3View = new ArrayList<>(
            Arrays.asList(UserFeature.user_view_c3_seq_m10, UserFeature.user_browse_cid3_1d_seq));

    public static List<UserFeature> skuCart = new ArrayList<>(
            Arrays.asList(UserFeature.user_cart_sku_seq_m10, UserFeature.user_add_cart_sku_1d_seq));

    // 浏览：
    public static List<UserFeature> cid3Cart = new ArrayList<>(
            Arrays.asList(UserFeature.user_cart_c3_seq_m10, UserFeature.user_add_cart_cid3_1d_seq));

    public static List<List<UserFeature>> levelTow = new ArrayList<>(
            Arrays.asList(skuOrder, cid3Order, skuView, cid3View, skuCart, cid3Cart));

    public static UserFeature getCacheKey(Action action, Target target, Period period) {
        int periodListIndex = Target.targets.length * action.ordinal() + target.ordinal();
        List<UserFeature> periodList = levelTow.get(periodListIndex);
        return periodList.get(period.ordinal());
    }

    public enum Action {

        ORDER(1), VIEW(1), CART(5);

        public static final Action[] actions = Action.values();

        private final int weight;

        Action(int weight) {
            this.weight = weight;
        }

        public int getWeight() {
            return this.weight;
        }

    }

    public enum Target {

        SKU(3), CID3(2);
        // SHOP(2)

        public static final Target[] targets = Target.values();

        private final int weight;

        Target(int weight) {
            this.weight = weight;
        }

        public int getWeight() {
            return this.weight;
        }

    }

    public enum Period {

        M10(5),
        // M30(3),
        D1(1);

        public static final Period[] periods = Period.values();

        private final int weight;

        Period(int weight) {
            this.weight = weight;
        }

        public int getWeight() {
            return this.weight;
        }

    }

}
