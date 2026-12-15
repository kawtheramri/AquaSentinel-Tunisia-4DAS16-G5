package support;

import org.springframework.web.client.RestClient;
import org.mockito.Mockito;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Minimal in-memory RestClient double for unit tests; it opens no connection. */
public final class RestClientStub {
    public record Call(String method,String uri,Object body) { }
    private final Map<String,Deque<Object>> replies=new HashMap<>();
    private final List<Call> calls=new ArrayList<>();
    private final RestClient client=(RestClient)Proxy.newProxyInstance(RestClient.class.getClassLoader(),new Class<?>[]{RestClient.class},(proxy,m,args)->{
        String method=m.getName().toUpperCase(Locale.ROOT);
        if (Set.of("GET","POST","PATCH","PUT","DELETE","HEAD","OPTIONS").contains(method))
            return requestSpec(method, m.getReturnType());
        if (m.getName().equals("mutate")) return Mockito.mock(RestClient.Builder.class);
        return defaultValue(m.getReturnType());
    });
    private final RestClient.Builder builder;
    public RestClientStub() {
        builder=Mockito.mock(RestClient.Builder.class);
        Mockito.lenient().when(builder.build()).thenReturn(client);
    }
    public RestClient.Builder builder() { return builder; }
    public void respond(String method,String uri,Object... values) { replies.put(key(method,uri),new ArrayDeque<>(Arrays.asList(values))); }
    public void fail(String method,String uri,RuntimeException failure) { respond(method,uri,failure); }
    public List<Call> calls() { return List.copyOf(calls); }
    private Object requestSpec(String method,Class<?> requestType) {
        class State { String uri; Object body; }
        State state=new State();
        return Proxy.newProxyInstance(requestType.getClassLoader(),new Class<?>[]{requestType},(proxy,m,args)->{
            if (m.getName().equals("uri")) {
                String template=String.valueOf(args[0]);
                if (args.length>1 && args[1] instanceof Object[] vars)
                    for (Object var : vars) template=template.replaceFirst("\\{[^}]+\\}",java.util.regex.Matcher.quoteReplacement(String.valueOf(var)));
                state.uri=template; return proxy;
            }
            if (m.getName().equals("body")) { state.body=args[0]; return proxy; }
            if (m.getName().equals("retrieve")) return responseSpec(method,state);
            if (m.getName().equals("toString")) return "RestClientStub("+method+" "+state.uri+")";
            return defaultValue(m.getReturnType());
        });
    }
    private Object responseSpec(String method,Object stateObject) {
        class StateView { String uri; Object body; }
        // The request state is a local class; read its public fields reflectively via the proxy invocation arguments below.
        return Proxy.newProxyInstance(RestClient.ResponseSpec.class.getClassLoader(),new Class<?>[]{RestClient.ResponseSpec.class},(proxy,m,args)->{
            if (m.getName().equals("body")) {
                Object requestState=stateObject;
                String uri=(String)field(requestState,"uri"); Object body=field(requestState,"body");
                calls.add(new Call(method,uri,body));
                Deque<Object> queue=replies.get(key(method,uri));
                Object result=queue==null || queue.isEmpty() ? null : queue.removeFirst();
                if (result instanceof RuntimeException ex) throw ex;
                return result;
            }
            if (m.getName().equals("toBodilessEntity")) {
                calls.add(new Call(method,(String)field(stateObject,"uri"),field(stateObject,"body")));
                return null;
            }
            return defaultValue(m.getReturnType());
        });
    }
    private Object field(Object o,String name) {
        try { var f=o.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(o); }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }
    private String key(String method,String uri) { return method.toUpperCase(Locale.ROOT)+" "+uri; }
    private Object defaultValue(Class<?> t) {
        if (!t.isPrimitive() || t==void.class) return null;
        if (t==boolean.class) return false; if (t==char.class) return '\0'; return 0;
    }
}
