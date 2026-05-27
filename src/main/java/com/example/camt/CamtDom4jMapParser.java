package com.example.camt;

import org.dom4j.Attribute;
import org.dom4j.Document;
import org.dom4j.Element;
import org.dom4j.io.SAXReader;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class CamtDom4jMapParser {

    private final Map<String, String> semanticLoopRules;
    private final Map<String, String> repeatedTextJoinRules;
    private final boolean includeAttributes;

    public CamtDom4jMapParser(
            Map<String, String> semanticLoopRules,
            Map<String, String> repeatedTextJoinRules,
            boolean includeAttributes
    ) {
        this.semanticLoopRules = new LinkedHashMap<>(Objects.requireNonNull(semanticLoopRules));
        this.repeatedTextJoinRules = new LinkedHashMap<>(Objects.requireNonNull(repeatedTextJoinRules));
        this.includeAttributes = includeAttributes;
    }

    public static CamtDom4jMapParser defaultParser() {
        Map<String, String> semanticLoopRules = new LinkedHashMap<>();
        semanticLoopRules.put("Document/BkToCstmrStmt/Stmt/Bal", "Tp/CdOrPrtry/Cd");

        Map<String, String> repeatedTextJoinRules = new LinkedHashMap<>();
        repeatedTextJoinRules.put("Ustrd", " ");
        repeatedTextJoinRules.put("AddtlRtrRsnInf", "|");
        repeatedTextJoinRules.put("AddtlRtrRsnLnf", "|");

        return new CamtDom4jMapParser(semanticLoopRules, repeatedTextJoinRules, true);
    }

    public Map<String, String> parse(InputStream inputStream) throws Exception {
        SAXReader reader = createSecureSaxReader();
        Document document = reader.read(inputStream);
        Element root = document.getRootElement();

        Map<String, String> result = new LinkedHashMap<>();
        parseElement(root, root.getName(), result);
        addSemanticLoopKeys(root, root.getName(), result);

        return result;
    }

    private SAXReader createSecureSaxReader() throws Exception {
        SAXReader reader = new SAXReader();
        reader.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        reader.setFeature("http://xml.org/sax/features/external-general-entities", false);
        reader.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        return reader;
    }

    private void parseElement(Element element, String path, Map<String, String> result) {
        putAttributes(element, path, result);

        List<Element> children = element.elements();
        if (children.isEmpty()) {
            putTextValue(element, path, result);
            return;
        }

        Map<String, List<Element>> groupedChildren = groupChildrenByName(children);

        for (Map.Entry<String, List<Element>> entry : groupedChildren.entrySet()) {
            String childName = entry.getKey();
            List<Element> sameNameChildren = entry.getValue();

            if (isConfiguredRepeatedTextNode(childName, sameNameChildren)) {
                parseRepeatedTextNodes(path, childName, sameNameChildren, result);
                continue;
            }

            for (int i = 0; i < sameNameChildren.size(); i++) {
                Element child = sameNameChildren.get(i);
                String childPath = buildChildPath(path, childName, i + 1, sameNameChildren.size());
                parseElement(child, childPath, result);
            }
        }
    }

    private Map<String, List<Element>> groupChildrenByName(List<Element> children) {
        Map<String, List<Element>> groupedChildren = new LinkedHashMap<>();
        for (Element child : children) {
            groupedChildren.computeIfAbsent(child.getName(), ignored -> new ArrayList<>()).add(child);
        }
        return groupedChildren;
    }

    private String buildChildPath(String parentPath, String childName, int index, int sameNameCount) {
        if (sameNameCount > 1) {
            return parentPath + "/" + childName + "[" + index + "]";
        }
        return parentPath + "/" + childName;
    }

    private boolean isConfiguredRepeatedTextNode(String childName, List<Element> sameNameChildren) {
        if (!repeatedTextJoinRules.containsKey(childName)) {
            return false;
        }

        for (Element child : sameNameChildren) {
            if (!child.elements().isEmpty()) {
                return false;
            }
        }

        return true;
    }

    private void parseRepeatedTextNodes(
            String parentPath,
            String childName,
            List<Element> nodes,
            Map<String, String> result
    ) {
        List<String> values = new ArrayList<>();

        for (int i = 0; i < nodes.size(); i++) {
            Element node = nodes.get(i);
            String value = node.getTextTrim();
            if (value.isEmpty()) {
                continue;
            }

            String indexedPath = parentPath + "/" + childName + "[" + (i + 1) + "]";
            result.put(indexedPath, value);
            putAttributes(node, indexedPath, result);
            values.add(value);
        }

        if (!values.isEmpty()) {
            String joinSeparator = repeatedTextJoinRules.getOrDefault(childName, " ");
            result.put(parentPath + "/" + childName, String.join(joinSeparator, values));
            result.put(parentPath + "/" + childName + "#count", String.valueOf(values.size()));
        }
    }

    private void putTextValue(Element element, String path, Map<String, String> result) {
        String value = element.getTextTrim();
        if (!value.isEmpty()) {
            result.put(path, value);
        }
    }

    private void putAttributes(Element element, String path, Map<String, String> result) {
        if (!includeAttributes) {
            return;
        }

        for (Attribute attribute : element.attributes()) {
            result.put(path + "/@" + attribute.getName(), attribute.getValue());
        }
    }

    private void addSemanticLoopKeys(Element root, String rootPath, Map<String, String> result) {
        Map<String, Integer> semanticValueCounter = new HashMap<>();
        walkAndAddSemanticLoopKeys(root, rootPath, result, semanticValueCounter);
    }

    private void walkAndAddSemanticLoopKeys(
            Element element,
            String path,
            Map<String, String> result,
            Map<String, Integer> semanticValueCounter
    ) {
        Map<String, List<Element>> groupedChildren = groupChildrenByName(element.elements());

        for (Map.Entry<String, List<Element>> entry : groupedChildren.entrySet()) {
            String childName = entry.getKey();
            List<Element> sameNameChildren = entry.getValue();
            String unindexedLoopPath = path + "/" + childName;
            String selectorPath = semanticLoopRules.get(unindexedLoopPath);

            for (int i = 0; i < sameNameChildren.size(); i++) {
                Element child = sameNameChildren.get(i);
                String childPath = buildChildPath(path, childName, i + 1, sameNameChildren.size());

                if (selectorPath != null) {
                    addSingleSemanticLoop(child, unindexedLoopPath, selectorPath, path, childName, result, semanticValueCounter);
                }

                walkAndAddSemanticLoopKeys(child, childPath, result, semanticValueCounter);
            }
        }
    }

    private void addSingleSemanticLoop(
            Element loopElement,
            String unindexedLoopPath,
            String selectorPath,
            String parentPath,
            String loopNodeName,
            Map<String, String> result,
            Map<String, Integer> semanticValueCounter
    ) {
        String semanticValue = childTextByPath(loopElement, selectorPath);
        if (semanticValue == null || semanticValue.isBlank()) {
            return;
        }

        String baseSemanticPath = parentPath + "/" + loopNodeName + "[" + semanticValue + "]";
        String semanticCounterKey = unindexedLoopPath + "[" + semanticValue + "]";
        int count = semanticValueCounter.getOrDefault(semanticCounterKey, 0) + 1;
        semanticValueCounter.put(semanticCounterKey, count);

        parseElement(loopElement, baseSemanticPath, result);

        if (count > 1) {
            parseElement(loopElement, baseSemanticPath + "[" + count + "]", result);
        }
    }

    private String childTextByPath(Element element, String relativePath) {
        Element current = element;
        for (String segment : splitPath(relativePath)) {
            current = current.element(segment);
            if (current == null) {
                return null;
            }
        }
        return current.getTextTrim();
    }

    private List<String> splitPath(String path) {
        if (path == null || path.isBlank()) {
            return Collections.emptyList();
        }

        List<String> segments = new ArrayList<>();
        for (String segment : path.split("/")) {
            if (!segment.isBlank()) {
                segments.add(segment);
            }
        }
        return segments;
    }

    public Map<String, List<String>> toMultiValueMap(Map<String, String> parsedMap) {
        Map<String, List<String>> multiValueMap = new LinkedHashMap<>();
        Set<String> repeatedBaseKeys = new HashSet<>();

        for (String key : parsedMap.keySet()) {
            for (String nodeName : repeatedTextJoinRules.keySet()) {
                String marker = "/" + nodeName + "[";
                int markerIndex = key.lastIndexOf(marker);
                if (markerIndex >= 0 && key.endsWith("]")) {
                    repeatedBaseKeys.add(key.substring(0, markerIndex) + "/" + nodeName);
                }
            }
        }

        for (String key : repeatedBaseKeys) {
            int count = parseCount(parsedMap.get(key + "#count"));
            List<String> values = new ArrayList<>();
            for (int i = 1; i <= count; i++) {
                String value = parsedMap.get(key + "[" + i + "]");
                if (value != null) {
                    values.add(value);
                }
            }
            multiValueMap.put(key, values);
        }

        return multiValueMap;
    }

    private int parseCount(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        return Integer.parseInt(value);
    }
}
