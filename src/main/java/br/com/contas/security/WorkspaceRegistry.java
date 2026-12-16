package br.com.contas.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;
import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Each workspace uses its own database and Flyway history. */
@Component
public class WorkspaceRegistry implements AutoCloseable {
    public record Member(String user,String token) {}
    public record SpaceConfig(String id,String url,String username,String password,List<Member> members) {}
    public record Identity(String user,String space,List<String> spaces) {}
    private final Map<String,HikariDataSource> sources=new LinkedHashMap<>();
    private final Map<String,String> userByToken=new HashMap<>();
    private final Map<String,Set<String>> spacesByToken=new HashMap<>();
    private final ThreadLocal<String> current=new ThreadLocal<>();
    public WorkspaceRegistry(DataSourceProperties properties,ObjectMapper json,
        @Value("${contas.api-token}") String localToken,@Value("${contas.spaces-json:[]}") String config) throws Exception {
        if (localToken.isBlank()) throw new IllegalArgumentException("Token local vazio.");
        List<SpaceConfig> configured=json.readValue(config,new TypeReference<>() {});
        HikariDataSource local=properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
        sources.put("local",local); grant("local","local",localToken);
        Set<String> urls=new HashSet<>(); urls.add(properties.determineUrl());
        String vendor=vendor(properties.determineUrl());
        try {
            for (SpaceConfig c:configured) {
                if (c.id()==null || !c.id().matches("[a-zA-Z0-9_-]{1,60}") || sources.containsKey(c.id()) ||
                    c.url()==null || !urls.add(c.url()) || !vendor.equals(vendor(c.url())) ||
                    c.members()==null || c.members().isEmpty())
                    throw new IllegalArgumentException("Espaço inválido, repetido ou com banco incompatível.");
                HikariDataSource ds=new HikariDataSource(); ds.setJdbcUrl(c.url());
                if (c.username()!=null) ds.setUsername(c.username());
                if (c.password()!=null) ds.setPassword(c.password());
                sources.put(c.id(),ds);
                for (Member m:c.members()) grant(c.id(),m.user(),m.token());
            }
            for (DataSource ds:sources.values()) Flyway.configure().dataSource(ds).load().migrate();
        } catch (Exception e) { close(); throw e; }
    }
    private String vendor(String url) {
        if (url==null || !url.startsWith("jdbc:")) throw new IllegalArgumentException("URL JDBC inválida.");
        int end=url.indexOf(':',5); if (end<0) throw new IllegalArgumentException("URL JDBC inválida.");
        return url.substring(0,end);
    }
    private void grant(String space,String user,String token) {
        if (user==null || user.isBlank() || user.length()>80 || token==null || token.isBlank())
            throw new IllegalArgumentException("Membro inválido.");
        String previous=userByToken.putIfAbsent(token,user);
        if (previous!=null && !previous.equals(user)) throw new IllegalArgumentException("Token associado a usuários diferentes.");
        spacesByToken.computeIfAbsent(token,x->new TreeSet<>()).add(space);
    }
    public Identity authenticate(String supplied,String requested) {
        if (supplied==null) return null;
        for (String token:userByToken.keySet()) {
            if (MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),supplied.getBytes(StandardCharsets.UTF_8))) {
                List<String> allowed=List.copyOf(spacesByToken.get(token));
                String selected=requested==null || requested.isBlank()?
                    (allowed.contains("local")?"local":allowed.getFirst()):requested;
                if (!allowed.contains(selected)) throw new SecurityException("Acesso ao espaço negado.");
                return new Identity(userByToken.get(token),selected,allowed);
            }
        }
        return null;
    }
    public void enter(String space) { current.set(space); }
    public void leave() { current.remove(); }
    public String currentSpace() { return Objects.requireNonNullElse(current.get(),"local"); }
    public DataSource source(String id) { return sources.get(id); }
    public List<String> users(String space) {
        return spacesByToken.entrySet().stream().filter(e->e.getValue().contains(space))
            .map(e->userByToken.get(e.getKey())).distinct().sorted().toList();
    }
    public Set<String> ids() { return Collections.unmodifiableSet(sources.keySet()); }
    @Override public void close() { sources.values().forEach(HikariDataSource::close); }
}
