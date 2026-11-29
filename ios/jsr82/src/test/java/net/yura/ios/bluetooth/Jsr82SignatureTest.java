package net.yura.ios.bluetooth;

import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the javax.bluetooth and javax.obex classes have exactly the public API of JSR-82 1.1.1, like the signature
 * tests of the JSR-82 TCK.
 * <p>
 * The signature files come from BlueCove (src/test/resources, Apache License 2.0), where they were used with
 * net.sf.jour SignatureTestCase. Every public/protected class member must match: modifiers, types, checked exceptions and
 * constant values, and no extra public/protected members may exist.
 */
public class Jsr82SignatureTest {

    private static final int CHECKED_MODIFIERS = Modifier.PUBLIC | Modifier.PROTECTED | Modifier.PRIVATE | Modifier.STATIC | Modifier.FINAL
            | Modifier.ABSTRACT;

    @Test
    public void testBluetoothSignature() throws Exception {
        assertSignature("jsr82-signature.xml", 13);
    }

    @Test
    public void testObexSignature() throws Exception {
        assertSignature("jsr82-obex-signature.xml", 8);
    }

    private void assertSignature(String resource, int expectedClasses) throws Exception {
        Document document;
        try (InputStream in = getClass().getResourceAsStream("/" + resource)) {
            document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
        }
        List<String> errors = new ArrayList<String>();
        int classes = 0;
        for (Element element : children(document.getDocumentElement(), null)) {
            classes++;
            assertClass(element, errors);
        }
        assertTrue(errors.isEmpty(), resource + " " + errors.size() + " signature errors:\n" + String.join("\n", errors));
        assertTrue(classes == expectedClasses, resource + " expected " + expectedClasses + " classes but was " + classes);
    }

    private void assertClass(Element element, List<String> errors) throws Exception {
        String name = element.getAttribute("name");
        Class<?> c;
        try {
            c = Class.forName(name);
        }
        catch (ClassNotFoundException e) {
            errors.add("missing class " + name);
            return;
        }
        boolean isInterface = "interface".equals(element.getTagName());
        if (c.isInterface() != isInterface) {
            errors.add(name + " interface expected " + isInterface);
        }
        // interfaces are always abstract
        int classModifiers = c.getModifiers() & CHECKED_MODIFIERS & (isInterface ? ~Modifier.ABSTRACT : ~0);
        compareModifiers(name, element.getAttribute("modifiers"), classModifiers, errors);
        String superclass = element.getAttribute("extends");
        if (!isInterface) {
            String actual = c.getSuperclass().getName();
            if (!(superclass.isEmpty() ? "java.lang.Object" : superclass).equals(actual)) {
                errors.add(name + " extends " + actual + " expected " + superclass);
            }
        }
        Set<String> interfaces = new TreeSet<String>();
        for (Element implement : children(element, "implements")) {
            for (Element i : children(implement, "interface")) {
                interfaces.add(i.getAttribute("name"));
            }
        }
        Set<String> actualInterfaces = new TreeSet<String>();
        for (Class<?> i : c.getInterfaces()) {
            actualInterfaces.add(i.getName());
        }
        if (!interfaces.equals(actualInterfaces)) {
            errors.add(name + " implements " + actualInterfaces + " expected " + interfaces);
        }

        Set<Member> expected = new HashSet<Member>();
        for (Element member : children(element, null)) {
            String tag = member.getTagName();
            String memberName = member.getAttribute("name");
            try {
                if ("field".equals(tag)) {
                    Field field = c.getDeclaredField(memberName);
                    expected.add(field);
                    String where = name + "." + memberName;
                    compareModifiers(where, member.getAttribute("modifiers"), field.getModifiers(), errors);
                    compareType(where, member.getAttribute("type"), field.getType(), errors);
                    if (member.hasAttribute("constant-value")) {
                        Object value = field.get(null);
                        if (!member.getAttribute("constant-value").equals(String.valueOf(value))) {
                            errors.add(where + " = " + value + " expected " + member.getAttribute("constant-value"));
                        }
                    }
                }
                else if ("constructor".equals(tag)) {
                    Constructor<?> constructor = c.getDeclaredConstructor(parameters(member));
                    expected.add(constructor);
                    String where = name + Arrays.toString(constructor.getParameterTypes());
                    compareModifiers(where, member.getAttribute("modifiers"), constructor.getModifiers(), errors);
                    compareExceptions(where, member, constructor.getExceptionTypes(), errors);
                }
                else if ("method".equals(tag)) {
                    Method method = c.getDeclaredMethod(memberName, parameters(member));
                    expected.add(method);
                    String where = name + "." + memberName + Arrays.toString(method.getParameterTypes());
                    compareModifiers(where, member.getAttribute("modifiers"), method.getModifiers(), errors);
                    compareType(where, member.getAttribute("return"), method.getReturnType(), errors);
                    compareExceptions(where, member, method.getExceptionTypes(), errors);
                }
            }
            catch (NoSuchFieldException | NoSuchMethodException e) {
                errors.add("missing " + tag + " " + name + "." + memberName + " " + e.getMessage());
            }
        }

        // no extra API
        List<Member> members = new ArrayList<Member>();
        members.addAll(Arrays.asList(c.getDeclaredFields()));
        members.addAll(Arrays.asList(c.getDeclaredConstructors()));
        members.addAll(Arrays.asList(c.getDeclaredMethods()));
        for (Member member : members) {
            boolean api = (member.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) != 0;
            if (api && !member.isSynthetic() && !expected.contains(member)) {
                errors.add("extra public API " + member);
            }
        }
    }

    private static Class<?>[] parameters(Element member) throws ClassNotFoundException {
        List<Element> parameters = children(member, "parameter");
        Class<?>[] types = new Class<?>[parameters.size()];
        for (int i = 0; i < types.length; i++) {
            types[i] = type(parameters.get(i).getAttribute("type"));
        }
        return types;
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        if (name.endsWith("[]")) {
            return java.lang.reflect.Array.newInstance(type(name.substring(0, name.length() - 2)), 0).getClass();
        }
        switch (name) {
            case "boolean": return boolean.class;
            case "byte": return byte.class;
            case "char": return char.class;
            case "short": return short.class;
            case "int": return int.class;
            case "long": return long.class;
            case "float": return float.class;
            case "double": return double.class;
            case "void": return void.class;
            default: return Class.forName(name);
        }
    }

    private static void compareType(String where, String expected, Class<?> actual, List<String> errors) throws ClassNotFoundException {
        if (type(expected.isEmpty() ? "void" : expected) != actual) {
            errors.add(where + " type " + actual.getName() + " expected " + expected);
        }
    }

    private static void compareModifiers(String where, String expected, int actual, List<String> errors) {
        int modifiers = 0;
        for (String modifier : expected.trim().split("\\s+")) {
            switch (modifier) {
                case "public": modifiers |= Modifier.PUBLIC; break;
                case "protected": modifiers |= Modifier.PROTECTED; break;
                case "private": modifiers |= Modifier.PRIVATE; break;
                case "static": modifiers |= Modifier.STATIC; break;
                case "final": modifiers |= Modifier.FINAL; break;
                case "abstract": modifiers |= Modifier.ABSTRACT; break;
                case "": break;
                default: errors.add(where + " unknown modifier " + modifier);
            }
        }
        if ((actual & CHECKED_MODIFIERS) != modifiers) {
            errors.add(where + " modifiers '" + Modifier.toString(actual & CHECKED_MODIFIERS) + "' expected '" + expected + "'");
        }
    }

    private static void compareExceptions(String where, Element member, Class<?>[] actual, List<String> errors) {
        Set<String> expected = new TreeSet<String>();
        for (Element exception : children(member, "exception")) {
            expected.add(exception.getAttribute("name"));
        }
        Set<String> checked = new TreeSet<String>();
        for (Class<?> exception : actual) {
            if (!RuntimeException.class.isAssignableFrom(exception) && !Error.class.isAssignableFrom(exception)) {
                checked.add(exception.getName());
            }
        }
        expected.removeIf(e -> {
            try {
                Class<?> type = Class.forName(e);
                return RuntimeException.class.isAssignableFrom(type) || Error.class.isAssignableFrom(type);
            }
            catch (ClassNotFoundException ex) {
                return false;
            }
        });
        if (!expected.equals(checked)) {
            errors.add(where + " throws " + checked + " expected " + expected);
        }
    }

    private static List<Element> children(Element parent, String tag) {
        List<Element> list = new ArrayList<Element>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element && (tag == null || tag.equals(((Element) node).getTagName()))) {
                list.add((Element) node);
            }
        }
        return list;
    }
}
