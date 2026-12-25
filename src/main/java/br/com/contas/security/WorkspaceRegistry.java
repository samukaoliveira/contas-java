package br.com.contas.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Stream;

/** Each workspace uses its own database and Flyway history. */
@Component
public class WorkspaceRegistry implements AutoCloseable, UserDetailsService {
    /** A space member can have a browser password, a mobile token, or both. */
    public record Member(String user, String token, String password) {}
    public record SpaceConfig(String id, String url, String username, String password, List<Member> members) {}
    public record Identity(String user, String space, List<String> spaces) {}

    private final Map<String,HikariDataSource> sources = new LinkedHashMap<>();
    private final Map<String,String> userByToken = new HashMap<>();
    private final Map<String,Set<String>> spacesByToken = new HashMap<>();
    private final Map<String,String> passwordByUser = new HashMap<>();
    private final Map<String,Set<String>> spacesByUser = new HashMap<>();
    private final ThreadLocal<String> current = new ThreadLocal<>();
    private final PasswordEncoder passwordEncoder;

    public WorkspaceRegistry(DataSourceProperties properties, ObjectMapper json, PasswordEncoder passwordEncoder,
        @Value("${contas.api-token}") String localToken,
        @Value("${contas.username:local}") String localUser,
        @Value("${contas.password:dev-local-change-me}") String localPassword,
        @Value("${contas.spaces-json:[]}") String config) throws Exception {
        this.passwordEncoder = passwordEncoder;
        if (localToken.isBlank()) throw new IllegalArgumentException("Token local vazio.");
        if (localUser == null || localUser.isBlank() || localPassword == null || localPassword.isBlank())
            throw new IllegalArgumentException("Usuário ou senha web local vazios.");
        List<SpaceConfig> configured = json.readValue(config, new TypeReference<>() {});
        if ("org.postgresql.Driver".equals(properties.getDriverClassName()) &&
                (properties.getUrl() == null || !properties.getUrl().startsWith("jdbc:postgresql://"))) {
            throw new IllegalArgumentException("Configure DATABASE_URL com uma URL jdbc:postgresql://.");
        }
        HikariDataSource local = properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
        sources.put("local", local);
        grantToken("local", "local", localToken);
        grantWebUser("local", localUser, localPassword);

        Set<String> urls = new HashSet<>();
        urls.add(properties.determineUrl());
        String vendor = vendor(properties.determineUrl());
        try {
            for (SpaceConfig c : configured) {
                if (c.id() == null || !c.id().matches("[a-zA-Z0-9_-]{1,60}") || sources.containsKey(c.id()) ||
                    c.url() == null || !urls.add(c.url()) || !vendor.equals(vendor(c.url())) ||
                    c.members() == null || c.members().isEmpty())
                    throw new IllegalArgumentException("Espaço inválido, repetido ou com banco incompatível.");
                HikariDataSource ds = new HikariDataSource();
                ds.setJdbcUrl(c.url());
                if (c.username() != null) ds.setUsername(c.username());
                if (c.password() != null) ds.setPassword(c.password());
                sources.put(c.id(), ds);
                for (Member m : c.members()) {
                    if (m.token() != null && !m.token().isBlank()) grantToken(c.id(), m.user(), m.token());
                    if (m.password() != null && !m.password().isBlank()) grantWebUser(c.id(), m.user(), m.password());
                    if ((m.token() == null || m.token().isBlank()) && (m.password() == null || m.password().isBlank()))
                        throw new IllegalArgumentException("Membro sem senha ou token.");
                }
            }
            for (DataSource ds : sources.values()) Flyway.configure().dataSource(ds).load().migrate();
        } catch (Exception e) {
            close();
            throw e;
        }
    }

    private String vendor(String url) {
        if (url == null || !url.startsWith("jdbc:")) throw new IllegalArgumentException("URL JDBC inválida.");
        int end = url.indexOf(':', 5);
        if (end < 0) throw new IllegalArgumentException("URL JDBC inválida.");
        return url.substring(0, end);
    }

    private void validateMember(String space, String user) {
        if (user == null || user.isBlank() || user.length() > 80)
            throw new IllegalArgumentException("Membro inválido.");
        if (!sources.containsKey(space)) throw new IllegalArgumentException("Espaço inexistente.");
    }

    private void grantToken(String space, String user, String token) {
        validateMember(space, user);
        if (token == null || token.isBlank()) throw new IllegalArgumentException("Token inválido.");
        String previous = userByToken.putIfAbsent(token, user);
        if (previous != null && !previous.equals(user))
            throw new IllegalArgumentException("Token associado a usuários diferentes.");
        spacesByToken.computeIfAbsent(token, x -> new TreeSet<>()).add(space);
    }

    private void grantWebUser(String space, String user, String password) {
        validateMember(space, user);
        if (password == null || password.isBlank()) throw new IllegalArgumentException("Senha inválida.");
        String encoded = passwordByUser.get(user);
        if (encoded == null) passwordByUser.put(user, passwordEncoder.encode(password));
        else if (!passwordEncoder.matches(password, encoded))
            throw new IllegalArgumentException("Usuário possui senhas diferentes entre espaços.");
        spacesByUser.computeIfAbsent(user, x -> new TreeSet<>()).add(space);
    }

    /** Authenticates bearer tokens retained for mobile clients. */
    public Identity authenticate(String supplied, String requested) {
        if (supplied == null) return null;
        for (String token : userByToken.keySet()) {
            if (MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
                List<String> allowed = List.copyOf(spacesByToken.get(token));
                String selected = selectSpace(allowed, requested);
                return new Identity(userByToken.get(token), selected, allowed);
            }
        }
        return null;
    }

    public Identity identityForUser(String user, String requested) {
        Set<String> userSpaces = spacesByUser.get(user);
        if (userSpaces == null || userSpaces.isEmpty()) throw new SecurityException("Usuário não associado a espaços.");
        List<String> allowed = List.copyOf(userSpaces);
        return new Identity(user, selectSpace(allowed, requested), allowed);
    }

    private String selectSpace(List<String> allowed, String requested) {
        String selected = requested == null || requested.isBlank() ?
            (allowed.contains("local") ? "local" : allowed.getFirst()) : requested;
        if (!allowed.contains(selected)) throw new SecurityException("Acesso ao espaço negado.");
        return selected;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String encoded = passwordByUser.get(username);
        Set<String> userSpaces = spacesByUser.get(username);
        if (encoded == null || userSpaces == null) throw new UsernameNotFoundException("Usuário não encontrado.");
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
        userSpaces.stream().map(space -> new SimpleGrantedAuthority("SPACE_" + space)).forEach(authorities::add);
        return User.withUsername(username).password(encoded).authorities(authorities).build();
    }

    public void enter(String space) { current.set(space); }
    public void leave() { current.remove(); }
    public String currentSpace() { return Objects.requireNonNullElse(current.get(), "local"); }
    public DataSource source(String id) { return sources.get(id); }

    public List<String> users(String space) {
        return Stream.concat(
                spacesByUser.entrySet().stream().filter(e -> e.getValue().contains(space)).map(Map.Entry::getKey),
                spacesByToken.entrySet().stream().filter(e -> e.getValue().contains(space)).map(e -> userByToken.get(e.getKey())))
            .distinct().sorted().toList();
    }

    public Set<String> ids() { return Collections.unmodifiableSet(sources.keySet()); }

    @Override
    public void close() { sources.values().forEach(HikariDataSource::close); }
}
