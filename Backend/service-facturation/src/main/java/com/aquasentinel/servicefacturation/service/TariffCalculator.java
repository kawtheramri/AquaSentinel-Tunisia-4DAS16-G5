package com.aquasentinel.servicefacturation.service;

import com.aquasentinel.servicefacturation.entity.InvoiceLine;
import com.aquasentinel.servicefacturation.entity.TariffPlan;
import com.aquasentinel.servicefacturation.entity.TariffTier;
import com.aquasentinel.servicefacturation.entity.WaterInvoice;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Calcul commun à la facturation (M1) et au dégrèvement (M2). */
@Component
public class TariffCalculator {

    /** Remplit les lignes et les montants de la facture pour le volume à facturer. */
    public void apply(WaterInvoice invoice, TariffPlan plan, double billedM3, double quotaM3) {
        invoice.getLines().clear();
        BigDecimal base = BigDecimal.ZERO;
        double covered = 0;
        for (TariffTier tier : plan.getTiers()) {
            double quantity = quantity(tier, billedM3);
            if (quantity <= 0) continue;
            InvoiceLine line = new InvoiceLine();
            line.setInvoice(invoice);
            line.setTierOrder(tier.getTierOrder());
            line.setQuantityM3(Math.round(quantity * 1000) / 1000.0);
            line.setUnitPrice(tier.getPricePerM3());
            line.setAmount(money(tier.getPricePerM3().multiply(BigDecimal.valueOf(quantity))));
            line.setLabel("Tranche " + tier.getTierOrder());
            invoice.getLines().add(line);
            base = base.add(line.getAmount());
            covered += quantity;
        }
        if (billedM3 - covered > 0.001) {
            throw new IllegalArgumentException("Les tranches du plan ne couvrent pas toute la consommation");
        }

        // Surtaxe : uniquement sur le coût de la partie au-dessus du quota
        BigDecimal overQuota = base.subtract(cost(plan, Math.min(billedM3, quotaM3))).max(BigDecimal.ZERO);
        BigDecimal surcharge = money(overQuota.multiply(plan.getSurchargeRate()));
        BigDecimal taxable = base.add(surcharge).add(plan.getFixedFee());
        BigDecimal tax = money(taxable.multiply(plan.getTaxRate()));

        invoice.setBaseAmount(base);
        invoice.setSurchargeAmount(surcharge);
        invoice.setFixedFees(plan.getFixedFee());
        invoice.setTaxAmount(tax);
        invoice.setTotalAmount(money(taxable.add(tax)));
    }

    private double quantity(TariffTier tier, double consumption) {
        double upper = tier.getToM3() == null ? consumption : Math.min(consumption, tier.getToM3());
        return Math.max(0, upper - tier.getFromM3());
    }

    public BigDecimal cost(TariffPlan plan, double consumption) {
        BigDecimal sum = BigDecimal.ZERO;
        for (TariffTier t : plan.getTiers()) {
            sum = sum.add(money(t.getPricePerM3().multiply(BigDecimal.valueOf(quantity(t, consumption)))));
        }
        return sum;
    }

    private BigDecimal money(BigDecimal v) {
        return v.setScale(3, RoundingMode.HALF_UP);
    }
}
