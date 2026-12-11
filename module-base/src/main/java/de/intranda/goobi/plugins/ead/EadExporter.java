package de.intranda.goobi.plugins.ead;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IFieldValue;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.IMetadataGroup;
import org.goobi.interfaces.IValue;
import org.jdom2.Attribute;
import org.jdom2.Document;
import org.jdom2.Element;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.persistence.NodeDataParser;
import de.intranda.goobi.plugins.persistence.NodeInitializer;

/**
 * Writes nodes into an ead document, using the xpaths of the configured fields.
 */

public class EadExporter {

    /** splits an xpath into its steps, but not on a slash within square brackets */
    private static final Pattern XPATH_SEPARATOR = Pattern.compile("/(?=[^\\]]*(?:\\[|$))");

    private final ArchiveManagementConfiguration configuration;

    private final EadNamespaces namespaces;

    /**
     * @param configuration the configuration to use; it is read again in place when another archive is opened
     * @param namespaces the namespaces to use for prefixed attributes
     */
    public EadExporter(ArchiveManagementConfiguration configuration, EadNamespaces namespaces) {
        this.configuration = configuration;
        this.namespaces = namespaces;
    }

    private ArchiveManagementConfiguration config() {
        return configuration;
    }

    /**
     * Create an ead document with the given node as root and all of its children.
     *
     * @param root the root node
     * @param historyRecorder called for the root node to record the export in its history, null to skip it
     * @return the ead document
     */
    public Document createDocument(IEadEntry root, Consumer<IEadEntry> historyRecorder) {
        Document document = new Document();
        Element eadRoot = new Element("ead", config().getNameSpaceWrite());
        document.setRootElement(eadRoot);

        addMetadata(eadRoot, root, eadRoot, historyRecorder);
        return document;
    }

    /**
     * Write a node and all of its children into an ead element.
     *
     * @param currentElement the element to write the node into
     * @param node the node to write, its metadata is loaded from the stored data of the node
     * @param xmlRootElement the root element of the document
     * @param historyRecorder called for the node that is written into the main ead element, to record the export in its history, null to skip it
     */
    public void addMetadata(Element currentElement, IEadEntry node, Element xmlRootElement, Consumer<IEadEntry> historyRecorder) {
        Map<String, List<IValue>> metadata = NodeDataParser.parse(node.getData());
        NodeInitializer.clearNode(node);

        for (IMetadataField emf : config().getConfiguredFields()) {
            List<IValue> values = metadata.get(emf.getName());
            if (emf.isGroup()) {
                NodeInitializer.loadGroupMetadata(node, emf, values);
            } else {
                IMetadataField toAdd = NodeInitializer.addFieldToEntry(node, emf, values);
                NodeInitializer.addFieldToNode(node, toAdd);
            }
        }

        boolean isMainElement = "ead".equals(currentElement.getName());
        if (isMainElement && historyRecorder != null) {
            historyRecorder.accept(node);
        }

        for (List<IMetadataField> area : List.of(node.getIdentityStatementAreaList(), node.getContextAreaList(),
                node.getContentAndStructureAreaAreaList(), node.getAccessAndUseAreaList(), node.getAlliedMaterialsAreaList(),
                node.getNotesAreaList(), node.getDescriptionControlAreaList())) {
            for (IMetadataField emf : area) {
                createEadElement(currentElement, isMainElement, emf, xmlRootElement);
            }
        }

        NodeInitializer.clearNode(node);

        if (StringUtils.isNotBlank(node.getId())) {
            currentElement.setAttribute("id", node.getId());
        }
        Element dsc = null;
        if (isMainElement) {
            Element archdesc = getOrCreateChild(currentElement, "archdesc");
            dsc = getOrCreateChild(archdesc, "dsc");
            addProcessTitle(dsc, node);
        } else {
            dsc = currentElement;
            if (node.getNodeType() != null) {
                currentElement.setAttribute("otherlevel", node.getNodeType().getNodeName());
            }
        }

        for (IEadEntry subNode : node.getSubEntryList()) {
            Element c = new Element("c", config().getNameSpaceWrite());
            dsc.addContent(c);
            addProcessTitle(c, subNode);
            addMetadata(c, subNode, xmlRootElement, historyRecorder);
        }
    }

    private Element getOrCreateChild(Element parent, String name) {
        Element child = parent.getChild(name, config().getNameSpaceWrite());
        if (child == null) {
            child = new Element(name, config().getNameSpaceWrite());
            parent.addContent(child);
        }
        return child;
    }

    private void addProcessTitle(Element element, IEadEntry node) {
        if (StringUtils.isNotBlank(node.getGoobiProcessTitle())) {
            Element altformavail = new Element("altformavail", config().getNameSpaceWrite());
            altformavail.setAttribute("localtype", "goobi_process");
            altformavail.setText(node.getGoobiProcessTitle());
            element.addContent(altformavail);
        }
    }

    private void createEadElement(Element xmlElement, boolean isMainElement, IMetadataField emf, Element xmlRootElement) {
        if (emf.isGroup()) {
            createEadGroupField(xmlElement, emf, isMainElement, xmlRootElement);
        } else {
            createEadValues(xmlElement, isMainElement, emf, xmlRootElement);
        }
    }

    private void createEadValues(Element xmlElement, boolean isMainElement, IMetadataField emf, Element xmlRootElement) {
        for (IFieldValue fv : emf.getValues()) {
            if ("person".equals(emf.getFieldType())) {
                createEadXmlPersonField(xmlElement, isMainElement, emf, fv);
            } else if ("corporate".equals(emf.getFieldType())) {
                createEadXmlCorporateField(xmlElement, isMainElement, emf, fv);
            } else if (StringUtils.isNotBlank(fv.getValuesForXmlExport())) {
                createEadXmlField(xmlElement, isMainElement, emf, fv, xmlRootElement);
            }
        }
    }

    private void createEadGroupField(Element xmlElement, IMetadataField groupField, boolean isMainElement, Element xmlRootElement) {
        if (!groupField.isFilled()) {
            return;
        }
        String xpath = getXpath(isMainElement, groupField);
        if (StringUtils.isBlank(xpath)) {
            // dont export internal fields
            return;
        }
        String[] fields = XPATH_SEPARATOR.split(xpath);
        String lastElement = fields[fields.length - 1];

        for (IMetadataGroup group : groupField.getGroups()) {
            Element groupElement = xpath.contains("ead:control/") ? xmlRootElement : xmlElement;
            // reuse elements until the last element
            for (int i = 0; i < fields.length - 1; i++) {
                String field = fields[i].trim();
                if (!".".equals(field)) {
                    groupElement = findElement(field, groupElement);
                }
            }
            // always create a new entry for the last element
            groupElement = createXmlElement(groupElement, nameOf(lastElement).replace("ead:", ""), conditionsOf(lastElement));

            for (IMetadataField subfield : group.getFields()) {
                createEadValues(groupElement, isMainElement, subfield, xmlRootElement);
            }
        }
    }

    private void createEadXmlCorporateField(Element xmlElement, boolean isMainElement, IMetadataField emf, IFieldValue metadataValue) {
        if (StringUtils.isBlank(emf.getXpath()) || StringUtils.isBlank(metadataValue.getMainName())) {
            // don't export internal or empty fields
            return;
        }
        Element element = navigate(xmlElement, getXpath(isMainElement, emf));
        createSubfield(element, emf, "mainValueXpath", metadataValue.getMainName());
        createSubfield(element, emf, "subValueXpath", metadataValue.getSubName());
        createSubfield(element, emf, "partValueXpath", metadataValue.getPartName());
        createAuthoritySubfield(element, emf, metadataValue);
    }

    private void createEadXmlPersonField(Element xmlElement, boolean isMainElement, IMetadataField emf, IFieldValue metadataValue) {
        if (StringUtils.isBlank(emf.getXpath())
                || StringUtils.isBlank(metadataValue.getFirstname()) && StringUtils.isBlank(metadataValue.getLastname())) {
            // don't export internal or empty fields
            return;
        }
        Element element = navigate(xmlElement, getXpath(isMainElement, emf));
        createSubfield(element, emf, "firstnameXpath", metadataValue.getFirstname());
        createSubfield(element, emf, "lastnameXpath", metadataValue.getLastname());
        createAuthoritySubfield(element, emf, metadataValue);
    }

    /**
     * Write a part of a person or corporate into the element, at the xpath configured for the part.
     */
    private void createSubfield(Element element, IMetadataField emf, String xpathName, String value) {
        if (StringUtils.isNotBlank(value)) {
            createElement(element, emf.getSubfieldMap().get(xpathName), value);
        }
    }

    private void createAuthoritySubfield(Element element, IMetadataField emf, IFieldValue metadataValue) {
        if (!"null".equals(metadataValue.getAuthorityValue())) {
            createSubfield(element, emf, "authorityValueXpath", metadataValue.getAuthorityValue());
        }
    }

    private void createEadXmlField(Element xmlElement, boolean isMainElement, IMetadataField emf, IFieldValue metadataValue,
            Element xmlRootElement) {
        if (StringUtils.isBlank(emf.getXpath())) {
            // don't export internal fields
            return;
        }
        String xpath = getXpath(isMainElement, emf);
        Element startElement = xpath.contains("ead:control/") ? xmlRootElement : xmlElement;
        Element element = createElement(startElement, xpath, metadataValue.getValuesForXmlExport());
        if (StringUtils.isNotBlank(metadataValue.getAuthorityType()) && StringUtils.isNotBlank(metadataValue.getAuthorityValue())) {
            element.setAttribute("SOURCE", metadataValue.getAuthorityType());
            element.setAttribute("AUTHFILENUMBER", metadataValue.getAuthorityValue());
        }
    }

    /**
     * Follow the xpath from the given element, reusing existing elements where their conditions match and creating the missing ones. An element
     * whose attribute named in the xpath is already set gets duplicated.
     *
     * @param start the element to start from
     * @param xpath the relative xpath
     * @return the element the xpath points to
     */
    private Element navigate(Element start, String xpath) {
        Element current = start;
        for (String segment : XPATH_SEPARATOR.split(xpath)) {
            String field = segment.trim();
            if (field.startsWith("@")) {
                current = duplicateIfAttributeIsSet(current, field.substring(1));
            } else if (!".".equals(field)) {
                current = findElement(field, current);
            }
        }
        return current;
    }

    /**
     * Write a value at the given xpath, creating the elements on the way. If the xpath ends in an element that already has content, a new sibling
     * is created for the value.
     *
     * @param currentElement the element to start from
     * @param xpath the relative xpath, ending in an element or an attribute
     * @param value the value to write
     * @return the element the value was written into or onto
     */
    public Element createElement(Element currentElement, String xpath, String value) {
        Element current = currentElement;
        boolean written = false;
        for (String segment : XPATH_SEPARATOR.split(xpath)) {
            String field = segment.trim();
            if (field.startsWith("@")) {
                String attribute = field.substring(1);
                current = duplicateIfAttributeIsSet(current, attribute);
                namespaces.setXmlAttribute(current, attribute, value);
                written = true;
            } else if (!".".equals(field)) {
                current = findElement(field, current);
            }
        }
        if (!written) {
            current = duplicateIfFilled(current);
            current.setText(value);
        }
        return current;
    }

    /**
     * A new sibling with the same attributes, except the given one, if the attribute is set already, otherwise the element itself.
     */
    private Element duplicateIfAttributeIsSet(Element element, String attribute) {
        if (namespaces.getXmlAttributeValue(element, attribute) == null) {
            return element;
        }
        Element duplicate = new Element(element.getName(), config().getNameSpaceWrite());
        for (Attribute attr : element.getAttributes()) {
            // attribute may be a prefixed name like xlink:href, compare against both spellings
            if (!attr.getQualifiedName().equals(attribute) && !attr.getName().equals(attribute)) {
                duplicate.setAttribute(attr.getName(), attr.getValue(), attr.getNamespace());
            }
        }
        element.getParent().addContent(duplicate);
        return duplicate;
    }

    /**
     * A new sibling with the same attributes and copies of the child elements if the element has content already, otherwise the element itself.
     */
    private Element duplicateIfFilled(Element element) {
        if (StringUtils.isBlank(element.getText()) && element.getChildren().isEmpty()) {
            return element;
        }
        Element duplicate = new Element(element.getName(), config().getNameSpaceWrite());
        for (Attribute attr : element.getAttributes()) {
            duplicate.setAttribute(attr.getName(), attr.getValue(), attr.getNamespace());
        }
        for (Element child : element.getChildren()) {
            Element duplicateChild = new Element(child.getName(), config().getNameSpaceWrite());
            duplicateChild.setText(child.getText());
            duplicate.addContent(duplicateChild);
        }
        element.getParent().addContent(duplicate);
        return duplicate;
    }

    /**
     * Find the child element described by one step of an xpath, like ead:unitid[@type='abc']. An existing child is reused if it matches the
     * conditions, otherwise a new one is created.
     */
    private Element findElement(String step, Element parent) {
        String field = step.replace("ead:", "");
        String name = nameOf(field);
        String conditions = conditionsOf(field);

        Element element = parent.getChild(name, config().getNameSpaceWrite());
        if (element == null || conditions != null && !matchesConditions(element, conditions)) {
            element = createXmlElement(parent, name, conditions);
        }
        return element;
    }

    /** the element name of an xpath step, without its conditions */
    private static String nameOf(String step) {
        int bracket = step.indexOf('[');
        return bracket < 0 ? step : step.substring(0, bracket);
    }

    /** the conditions of an xpath step like [@type='abc'][not(@label)], null if there are none */
    private static String conditionsOf(String step) {
        int bracket = step.indexOf('[');
        return bracket < 0 ? null : step.substring(bracket);
    }

    private boolean matchesConditions(Element element, String conditions) {
        for (String condition : conditions.split("\\[")) {
            if (StringUtils.isBlank(condition)) {
                continue;
            }
            boolean matches;
            if (condition.trim().startsWith("not")) {
                // [not(@type='abc')] or [not(@type)]
                String negated = condition.substring(condition.indexOf('(') + 2, condition.indexOf(')'));
                matches = !attributeMatches(element, negated);
            } else {
                // [@type='abc'] or [@type]
                matches = attributeMatches(element, stripCondition(condition, 1));
            }
            if (!matches) {
                return false;
            }
        }
        return true;
    }

    /**
     * Check a condition like type='abc' (the attribute has the value) or type (the attribute is set).
     */
    private boolean attributeMatches(Element element, String condition) {
        int equals = condition.indexOf('=');
        if (equals < 0) {
            return StringUtils.isNotBlank(namespaces.getXmlAttributeValue(element, condition));
        }
        String value = namespaces.getXmlAttributeValue(element, condition.substring(0, equals));
        return StringUtils.isNotBlank(value) && value.equals(condition.substring(equals + 1).replace("'", ""));
    }

    /**
     * Remove the given number of leading characters and the closing bracket from a condition.
     */
    private static String stripCondition(String condition, int start) {
        int end = condition.lastIndexOf(']');
        return (end < 0 ? condition.substring(start) : condition.substring(start, end)).trim();
    }

    private String getXpath(boolean isMainElement, IMetadataField emf) {
        String xpath = emf.getXpath();
        if (xpath.endsWith("[1]")) {
            xpath = xpath.replace("[1]", "");
        }
        if (xpath.matches("\\(.+\\|.*\\)")) {
            String[] parts = xpath.substring(1, xpath.lastIndexOf(")")).split("\\|");

            for (String part : parts) {
                boolean partOfMainElement = part.contains("archdesc") || part.contains("eadheader");
                if (isMainElement == partOfMainElement) {
                    xpath = part;
                }
            }
        }
        return xpath;
    }

    /**
     * Create a new child element and add the attributes and sub elements given in the conditions, as far as they define a value.
     */
    private Element createXmlElement(Element parent, String name, String conditions) {
        Element element = new Element(name, config().getNameSpaceWrite());
        parent.addContent(element);
        if (conditions == null) {
            return element;
        }
        for (String condition : conditions.split("\\[")) {
            if (StringUtils.isBlank(condition) || condition.trim().startsWith("not")) {
                continue;
            }
            //is it an attribute or a subelement?
            if (condition.startsWith("@")) {
                String[] attr = stripCondition(condition, 1).split("=");
                if (attr.length > 1) {
                    namespaces.setXmlAttribute(element, attr[0], attr[1].replace("'", ""));
                }
            } else {
                String[] child = stripCondition(condition, 0).split("=");
                if (child.length > 1) {
                    Element eltChild = new Element(child[0], config().getNameSpaceWrite());
                    eltChild.setText(child[1].replace("'", ""));
                    element.addContent(eltChild);
                }
            }
        }
        return element;
    }
}
