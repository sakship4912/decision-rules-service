package com.rulesengine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class DrainFilterTest {
    @Test
    void closesConnectionsOnlyWhileDraining(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("draining");
        DrainFilter filter = new DrainFilter(file);
        assertThat(connectionHeader(filter)).isNull();
        Files.createFile(file);
        assertThat(connectionHeader(filter)).isEqualTo("close");
    }

    private String connectionHeader(DrainFilter filter) throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest(), response, new MockFilterChain());
        return response.getHeader("Connection");
    }
}
