package com.paytrace.tx;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Embeddable
public class SourceRecord {
    @Enumerated(EnumType.STRING) public Types.Source source;
    @Enumerated(EnumType.STRING) public Types.SourceStatus status;
    public BigDecimal amount;
    public String currency;
}
