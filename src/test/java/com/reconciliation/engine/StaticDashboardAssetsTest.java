package com.reconciliation.engine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class StaticDashboardAssetsTest {

    @Test
    void dashboardStaticAssetsAndDemoCsvExistOnClasspath() {
        assertThat(new ClassPathResource("static/index.html").exists()).isTrue();
        assertThat(new ClassPathResource("static/styles.css").exists()).isTrue();
        assertThat(new ClassPathResource("static/app.js").exists()).isTrue();
        assertThat(new ClassPathResource("static/samples/sample_invoices.csv").exists()).isTrue();
    }
}
