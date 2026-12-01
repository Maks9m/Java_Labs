package ua.kpi.comsys.vthreads;

import java.io.IOException;

public interface CreditAgency {

    String name();

    RiskScore assess(CreditRequest request) throws IOException, InterruptedException;
}
