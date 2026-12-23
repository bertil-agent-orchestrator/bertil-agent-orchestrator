package bertil.orchestrator.utils;

import bertil.orchestrator.exceptions.BertilException;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.introspector.BeanAccess;
import org.yaml.snakeyaml.introspector.Property;
import org.yaml.snakeyaml.introspector.PropertyUtils;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Representer;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

// Converts data models (classes with public fields, such as TeamTemplate) to YAML and back, like JSONUtil does for JSON.
// A new Yaml is made for every call, since SnakeYAML's is not thread-safe.
public abstract class YAMLUtil {

    // Converts an object to YAML, one field per line in the order the class declares them; fields that are null are left out, and a text with line breaks is written as a block, so it stays readable.
    public static String toString(Object object) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        // A long line stays one line, so searching in the file and comparing two versions of it work as expected
        options.setSplitLines(false);
        // Non-ASCII characters, such as ö, as they are
        options.setAllowUnicode(true);
        Representer representer = new DataModelRepresenter(options);
        representer.setPropertyUtils(new DeclaredOrderPropertyUtils());
        // As a plain map, or the YAML would start with the name of the Java class, which breaks when the class is renamed
        return new Yaml(representer, options).dumpAs(object, Tag.MAP, DumperOptions.FlowStyle.BLOCK);
    }

    // Parses YAML into an object of the class; null for an empty text. Throws a BertilException that says where the problem is for invalid YAML, a field the class doesn't have (such as a misspelled one) or the same field twice.
    public static <T> T parse(String yaml, Class<T> c) throws BertilException {
        // By default SnakeYAML refuses YAML that names a Java class to create, so a file can't run code
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        try {
            return new Yaml(new Constructor(c, options)).loadAs(yaml, c);
        } catch (Exception exception) {
            throw new BertilException(exception);
        }
    }

    // Parses a YAML list of keys and values into a map, in the order of the file; empty for an empty text. Throws a BertilException for invalid YAML, the same key twice or anything but keys and values.
    public static Map<String, Object> parseMap(String yaml) throws BertilException {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        Object document;
        // SafeConstructor only makes plain values, lists and maps
        try {
            document = new Yaml(new SafeConstructor(options)).load(yaml);
        } catch (Exception exception) {
            throw new BertilException(exception);
        }
        Map<String, Object> values = new LinkedHashMap<>();
        // Only a map has keys; a list or a lone value is a mistake
        if (document instanceof Map<?, ?> map) {
            map.forEach((key, value) -> values.put(String.valueOf(key), value));
        } else if (document != null) {
            throw new BertilException("Expected lines of the form key: value.");
        }
        return values;
    }

    // Writes data models the way JSONUtil does: without the fields that are null.
    private static class DataModelRepresenter extends Representer {

        // Takes the options the YAML is written with.
        DataModelRepresenter(DumperOptions options) {
            super(options);
        }

        // Returning null leaves the field out.
        @Override
        protected NodeTuple representJavaBeanProperty(Object bean, Property property, Object value, Tag customTag) {
            return value == null ? null : super.representJavaBeanProperty(bean, property, value, customTag);
        }

    }

    // Keeps the fields in the order the class declares them; SnakeYAML sorts them by name otherwise.
    private static class DeclaredOrderPropertyUtils extends PropertyUtils {

        @Override
        protected Set<Property> createPropertySet(Class<?> type, BeanAccess beanAccess) {
            return new LinkedHashSet<>(this.getPropertiesMap(type, beanAccess).values());
        }

    }

}
