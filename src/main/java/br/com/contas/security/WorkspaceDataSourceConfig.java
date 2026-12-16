package br.com.contas.security;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;
import javax.sql.DataSource;
import java.util.*;

@Configuration
public class WorkspaceDataSourceConfig {
    @Bean @Primary DataSource dataSource(WorkspaceRegistry registry) {
        AbstractRoutingDataSource routing=new AbstractRoutingDataSource() {
            @Override protected Object determineCurrentLookupKey() { return registry.currentSpace(); }
        };
        Map<Object,Object> targets=new HashMap<>();
        for (String id:registry.ids()) targets.put(id,registry.source(id));
        routing.setTargetDataSources(targets); routing.setDefaultTargetDataSource(registry.source("local"));
        routing.setLenientFallback(false); routing.afterPropertiesSet(); return routing;
    }
}
