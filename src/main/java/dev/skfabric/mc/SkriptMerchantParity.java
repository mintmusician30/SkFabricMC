package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Free-standing merchants (no villager needed), merchant recipes and their properties, and opening trade screens. */
public final class SkriptMerchantParity {
    private SkriptMerchantParity() {}

    /** A merchant that is just a name and a list of offers. */
    public static final class CustomMerchant implements Merchant {
        final String name; MerchantOffers offers = new MerchantOffers(); Player trading; int xp;
        CustomMerchant(String name) { this.name = name; }
        @Override public void setTradingPlayer(Player p) { trading = p; }
        @Override public Player getTradingPlayer() { return trading; }
        @Override public MerchantOffers getOffers() { return offers; }
        @Override public void overrideOffers(MerchantOffers o) { offers = o; }
        @Override public void notifyTrade(MerchantOffer offer) { offer.increaseUses(); }
        @Override public void notifyTradeUpdated(ItemStack s) { }
        @Override public int getVillagerXp() { return xp; }
        @Override public void overrideXp(int x) { xp = x; }
        @Override public boolean showProgressBar() { return false; }
        @Override public SoundEvent getNotifyTradeSound() { return SoundEvents.VILLAGER_YES; }
        @Override public boolean isClientSide() { return false; }
        @Override public boolean stillValid(Player p) { return trading == p; }
        @Override public String toString() { return "merchant '" + name + "'"; }
    }

    private static Object field(Object o, String n) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) { try { var f = k.getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException e) { /* next */ } }
        return null;
    }
    private static void setField(Object o, String n, Object v) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) { try { var f = k.getDeclaredField(n); f.setAccessible(true); f.set(o, v); return; } catch (ReflectiveOperationException | RuntimeException e) { /* next */ } }
    }
    private static MerchantOffers offersOf(Object o) {
        if (o instanceof CustomMerchant m) return m.offers;
        if (o instanceof AbstractVillager v) return v.getOffers();
        return null;
    }
    private static ItemCost cost(ItemStack s) { return new ItemCost(s.getItem(), Math.max(1, s.getCount())); }
    private static Object intField(String n, MerchantOffer o) { return field(o, n) instanceof Number x ? (Object) x.doubleValue() : null; }

    public static void register() {
        expr("[new ]merchant named %string%[ to (copy|clone) %-objects%]", a -> Expr.fn(c -> {
            CustomMerchant m = new CustomMerchant(Types.str(a[0].one(c)));
            if (a[1] != null) { MerchantOffers src = offersOf(a[1].one(c)); if (src != null) for (MerchantOffer o : src) m.offers.add(new MerchantOffer(o.getItemCostA(), o.getItemCostB(), o.getResult().copy(), o.getUses(), o.getMaxUses(), o.getXp(), o.getPriceMultiplier(), o.getDemand())); }
            return m; }));
        expr("[a[n]] [new] merchant recipe with result %itemtype% using %itemtype%[ and %-itemtype%][ with max uses %-number%]", a -> Expr.fn(c -> {
            ItemStack res = Mc.stackOf(a[0].one(c)), a1 = Mc.stackOf(a[1].one(c)); if (res == null || a1 == null) return null;
            ItemStack a2 = a[2] == null ? null : Mc.stackOf(a[2].one(c));
            return new MerchantOffer(cost(a1), a2 == null ? Optional.empty() : Optional.of(cost(a2)), res.copy(), 0, a[3] == null ? 12 : (int) Types.toNum(a[3].one(c)), 1, 0.05f); }));
        expr("[all] merchant recipes of %objects%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { MerchantOffers l = offersOf(o); if (l != null) out.addAll(l); } return out; });
        expr("merchant recipe %number% of %objects%", a -> c -> { List<Object> out = new ArrayList<>(); int i = (int) Types.toNum(a[0].one(c)) - 1;
            for (Object o : a[1].all(c)) { MerchantOffers l = offersOf(o); if (l != null && i >= 0 && i < l.size()) out.add(l.get(i)); } return out; });
        expr("ingredients of merchant recipe %objects%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof MerchantOffer m) { out.add(m.getBaseCostA()); if (!m.getCostB().isEmpty()) out.add(m.getCostB()); } return out; });
        expr("result [item] of merchant recipe %objects%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof MerchantOffer m) out.add(m.getResult()); return out; });

        add("merchant recipe demand", o -> o instanceof MerchantOffer m ? (Object) (double) m.getDemand() : null, (o, v) -> { if (o instanceof MerchantOffer m && v != null) setField(m, "demand", (int) Types.toNum(v)); });
        add("merchant recipe max uses", o -> o instanceof MerchantOffer m ? (Object) (double) m.getMaxUses() : null, (o, v) -> { if (o instanceof MerchantOffer m && v != null) setField(m, "maxUses", Math.max(0, (int) Types.toNum(v))); });
        add("merchant recipe price multiplier", o -> o instanceof MerchantOffer m ? (Object) (double) m.getPriceMultiplier() : null, (o, v) -> { if (o instanceof MerchantOffer m && v != null) setField(m, "priceMultiplier", (float) Types.toNum(v)); });
        add("merchant recipe special price", o -> o instanceof MerchantOffer m ? (Object) (double) m.getSpecialPriceDiff() : null, (o, v) -> { if (o instanceof MerchantOffer m && v != null) m.setSpecialPriceDiff((int) Types.toNum(v)); });
        add("merchant recipe uses", o -> o instanceof MerchantOffer m ? (Object) (double) m.getUses() : null, (o, v) -> { if (o instanceof MerchantOffer m && v != null) setField(m, "uses", Math.max(0, (int) Types.toNum(v))); });
        add("merchant recipe villager experience", o -> o instanceof MerchantOffer m ? (Object) (double) m.getXp() : null, (o, v) -> { if (o instanceof MerchantOffer m && v != null) setField(m, "xp", (int) Types.toNum(v)); });

        effect("add merchant recipe[s] %objects% to %objects%", (c, a) -> { for (Object t : a[1].all(c)) { MerchantOffers l = offersOf(t); if (l != null) for (Object o : a[0].all(c)) if (o instanceof MerchantOffer m) l.add(m); } });
        effect("open merchant %objects% to %player%", (c, a) -> {
            Object m = a[0].one(c); ServerPlayer p = Mc.players(a[1], c).stream().findFirst().orElse(null); if (p == null) return;
            if (m instanceof CustomMerchant cm) { cm.setTradingPlayer(p); cm.openTradingScreen(p, Mc.text(cm.name), 1); }
            else if (m instanceof AbstractVillager v) v.openTradingScreen(p, v.getDisplayName(), 1);
        });
    }
}
