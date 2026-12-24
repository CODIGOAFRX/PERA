package com.peraerp.finance.receivable;
import com.peraerp.finance.payment.PaymentScheduleRule;
import org.springframework.stereotype.Component;
import java.math.*;
import java.time.LocalDate;
import java.util.*;
@Component
public class PaymentScheduleCalculator {
    private static final BigDecimal HUNDRED=new BigDecimal("100");
    public List<ScheduleItem> calculate(BigDecimal total,LocalDate issueDate,List<PaymentScheduleRule> rules){
        if(total==null||total.signum()<=0) throw new IllegalArgumentException("El total debe ser mayor que cero.");
        if(issueDate==null) throw new IllegalArgumentException("La fecha de emisión es obligatoria.");
        if(rules==null||rules.isEmpty()) throw new IllegalArgumentException("Se necesita al menos una regla de vencimiento.");
        List<ScheduleItem> result=new ArrayList<>(); BigDecimal assigned=BigDecimal.ZERO;
        // En céntimos, y la diferencia del redondeo al primer plazo.
        List<BigDecimal> amounts=new ArrayList<>();
        for(PaymentScheduleRule rule:rules){BigDecimal amount=total.multiply(rule.getPercentage()).divide(HUNDRED,2,RoundingMode.HALF_UP);amounts.add(amount);assigned=assigned.add(amount);}
        amounts.set(0,amounts.getFirst().add(total.subtract(assigned)));
        for(int i=0;i<rules.size();i++){
            PaymentScheduleRule rule=rules.get(i);
            if(amounts.get(i).signum()>0) result.add(new ScheduleItem(rule.getInstallmentNumber(),issueDate.plusDays(rule.getDueDays()),amounts.get(i)));
        }
        return List.copyOf(result);
    }
}
