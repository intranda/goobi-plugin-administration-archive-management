package de.intranda.goobi.plugins.ead;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IFieldValue;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.IMetadataGroup;
import org.goobi.interfaces.IValue;
import org.jdom2.Attribute;
import org.jdom2.Document;
import org.jdom2.Element;

import de.intranda.goobi.plugins.ead.EadNamespaces;
import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.persistence.NodeDataParser;
import de.intranda.goobi.plugins.persistence.NodeInitializer;

import lombok.extern.log4j.Log4j2;

/**
 * Writes nodes into an ead document, using the xpaths of the configured fields.
 */
@Log4j2
public class EadExporter {

    private final Supplier<ArchiveManagementConfiguration> configuration;

    private final EadNamespaces namespaces;

    /**
     * @param configuration the configuration to use, asked for every time as the configuration can be read again
     * @param namespaces the namespaces to use for prefixed attributes
     */
    public EadExporter(Supplier<ArchiveManagementConfiguration> configuration, EadNamespaces namespaces) {
        this.configuration = configuration;
        this.namespaces = namespaces;
    }

    private ArchiveManagementConfiguration config() {
        return configuration.get();
    }

    /**
     * Create an ead document with the given node as root and all of its children.
     *
     * @param root the root node
     * @param historyRecorder called for the root node to record the export in its history, null to skip it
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
        boolean isMainElement = false;

        Map<String, List<IValue>> metadata = NodeDataParser.parse(node.getData());
        node.getIdentityStatementAreaList().clear();
        node.getContextAreaList().clear();
        node.getContentAndStructureAreaAreaList().clear();
        node.getAccessAndUseAreaList().clear();
        node.getAlliedMaterialsAreaList().clear();
        node.getNotesAreaList().clear();
        node.getDescriptionControlAreaList().clear();

        for (IMetadataField emf : config().getConfiguredFields()) {
            List<IValue> values = metadata.get(emf.getName());
            if (emf.isGroup()) {
                NodeInitializer.loadGroupMetadata(node, emf, values);

            } else {
                IMetadataField toAdd = NodeInitializer.addFieldToEntry(node, emf, values);
                NodeInitializer.addFieldToNode(node, toAdd);
            }
        }

        if ("ead".equals(currentElement.getName())) {
            isMainElement = true;
            if (historyRecorder != null) {
                historyRecorder.accept(node);
            }
        }

        for (IMetadataField emf : node.getIdentityStatementAreaList()) {
            createEadElement(currentElement, isMainElement, emf, xmlRootElement);
        }
        for (IMetadataField emf : node.getContextAreaList()) {
            createEadElement(currentElement, isMainElement, emf, xmlRootElement);
        }
        for (IMetadataField emf : node.getContentAndStructureAreaAreaList()) {
            createEadElement(currentElement, isMainElement, emf, xmlRootElement);
        }
        for (IMetadataField emf : node.getAccessAndUseAreaList()) {
            createEadElement(currentElement, isMainElement, emf, xmlRootElement);
        }
        for (IMetadataField emf : node.getAlliedMaterialsAreaList()) {
            createEadElement(currentElement, isMainElement, emf, xmlRootElement);
        }
        for (IMetadataField emf : node.getNotesAreaList()) {
            createEadElement(currentElement, isMainElement, emf, xmlRootElement);
        }
        for (IMetadataField emf : node.getDescriptionControlAreaList()) {
            createEadElement(currentElement, isMainElement, emf, xmlRootElement);
        }

        node.getIdentityStatementAreaList().clear();
        node.getContextAreaList().clear();
        node.getContentAndStructureAreaAreaList().clear();
        node.getAccessAndUseAreaList().clear();
        node.getAlliedMaterialsAreaList().clear();
        node.getNotesAreaList().clear();
        node.getDescriptionControlAreaList().clear();

        Element dsc = null;
        if (isMainElement) {
            if (StringUtils.isNotBlank(node.getId())) {
                currentElement.setAttribute("id", node.getId());
            }
            Element archdesc = currentElement.getChild("archdesc", config().getNameSpaceWrite());
            if (archdesc == null) {
                archdesc = new Element("archdesc", config().getNameSpaceWrite());
                currentElement.addContent(archdesc);
            }
            dsc = archdesc.getChild("dsc", config().getNameSpaceWrite());
            if (dsc == null) {
                dsc = new Element("dsc", config().getNameSpaceWrite());
                archdesc.addContent(dsc);
            }

            if (StringUtils.isNotBlank(node.getGoobiProcessTitle())) {
                Element altformavail = new Element("altformavail", config().getNameSpaceWrite());
                altformavail.setAttribute("localtype", "goobi_process");
                altformavail.setText(node.getGoobiProcessTitle());
                dsc.addContent(altformavail);
            }

        } else {
            dsc = currentElement;
            if (StringUtils.isNotBlank(node.getId())) {
                currentElement.setAttribute("id", node.getId());
            }
            if (node.getNodeType() != null) {
                currentElement.setAttribute("otherlevel", node.getNodeType().getNodeName());
            }
        }

        for (IEadEntry subNode : node.getSubEntryList()) {
            if (dsc == null) {
                dsc = new Element("dsc", config().getNameSpaceWrite());
                currentElement.addContent(dsc);
            }

            Element c = new Element("c", config().getNameSpaceWrite());
            dsc.addContent(c);
            if (StringUtils.isNotBlank(subNode.getGoobiProcessTitle())) {
                Element altformavail = new Element("altformavail", config().getNameSpaceWrite());
                altformavail.setAttribute("localtype", "goobi_process");
                altformavail.setText(subNode.getGoobiProcessTitle());
                c.addContent(altformavail);
            }

            addMetadata(c, subNode, xmlRootElement, historyRecorder);
        }
    }

    private void createEadElement(Element xmlElement, boolean isMainElement, IMetadataField emf, Element xmlRootElement) {
        if (emf.isGroup()) {
            createEadGroupField(xmlElement, emf, isMainElement, xmlRootElement);
        } else {
            for (IFieldValue fv : emf.getValues()) {
                if ("person".equals(emf.getFieldType())) {
                    createEadXmlPersonField(xmlElement, isMainElement, emf, fv, xmlRootElement);
                } else if ("corporate".equals(emf.getFieldType())) {
                    createEadXmlCorporateField(xmlElement, isMainElement, emf, fv, xmlRootElement);
                } else if (StringUtils.isNotBlank(fv.getValuesForXmlExport())) {
                    createEadXmlField(xmlElement, isMainElement, emf, fv, xmlRootElement);
                }
            }
        }
    }

    private void createEadGroupField(Element xmlElement, IMetadataField groupField, boolean isMainElement, Element xmlRootElement) {

        if (!groupField.isFilled()) {
            return;
        }

        for (IMetadataGroup group : groupField.getGroups()) {

            String xpath = getXpath(isMainElement, groupField);
            if (StringUtils.isBlank(xpath)) {
                // dont export internal fields
                return;
            }

            String strRegex = "/(?=[^\\]]*(?:\\[|$))";
            String[] fields = xpath.split(strRegex);

            Element groupElement = xmlElement;
            if (xpath.contains("ead:control/")) {
                groupElement = xmlRootElement;
            }

            String lastElement = fields[fields.length - 1];

            String[] prevElements = Arrays.copyOf(fields, fields.length - 1);

            for (int i = 0; i < prevElements.length; i++) {
                String field = fields[i].trim();
                if (!".".equals(field)) {
                    // reuse elements until the last element
                    groupElement = findElement(field, groupElement);
                }
            }

            // always create a new entry for the last element
            String conditions = null;
            if (lastElement.contains("[")) {
                conditions = lastElement.substring(lastElement.indexOf("["));
                lastElement = lastElement.substring(0, lastElement.indexOf("["));
            }
            lastElement = lastElement.replace("ead:", "");
            groupElement = createXmlElement(groupElement, lastElement, conditions);

            for (IMetadataField subfield : group.getFields()) {
                for (IFieldValue fv : subfield.getValues()) {
                    if ("person".equals(subfield.getFieldType())) {
                        createEadXmlPersonField(groupElement, isMainElement, subfield, fv, xmlRootElement);
                    } else if ("corporate".equals(subfield.getFieldType())) {
                        createEadXmlCorporateField(groupElement, isMainElement, subfield, fv, xmlRootElement);
                    } else if (StringUtils.isNotBlank(fv.getValuesForXmlExport())) {
                        createEadXmlField(groupElement, isMainElement, subfield, fv, xmlRootElement);
                    }
                }
            }
        }
    }

    private void createEadXmlCorporateField(Element xmlElement, boolean isMainElement, IMetadataField emf, IFieldValue metadataValue,
            Element xmlRootElement) {
        if (StringUtils.isBlank(emf.getXpath())) {
            // don't export internal fields
            return;
        }

        if (StringUtils.isBlank(metadataValue.getMainName())) {
            // don't export empty fields
            return;
        }
        // create person root element
        Element currentElement = xmlElement;
        String xpath = getXpath(isMainElement, emf);
        String strRegex = "/(?=[^\\]]*(?:\\[|$))";
        String[] fields = xpath.split(strRegex);
        for (String field : fields) {
            field = field.trim();
            if (".".equals(field)) {
                // do nothing
            }
            // check if its an element or attribute
            else if (field.startsWith("@")) {
                field = field.substring(1);
                // create attribute on current element
                // duplicate current element if attribute is not empty
                if (namespaces.getXmlAttributeValue(currentElement, field) != null) {
                    Element duplicate = new Element(currentElement.getName(), config().getNameSpaceWrite());
                    for (Attribute attr : currentElement.getAttributes()) {
                        // field may be a prefixed name like xlink:href, compare against both spellings
                        if (!attr.getQualifiedName().equals(field) && !attr.getName().equals(field)) {
                            duplicate.setAttribute(attr.getName(), attr.getValue(), attr.getNamespace());
                        }
                    }
                    currentElement.getParent().addContent(duplicate);
                    currentElement = duplicate;
                }
            } else {
                currentElement = findElement(field, currentElement);
            }
        }

        // sub element for main name
        if (StringUtils.isNotBlank(metadataValue.getMainName())) {
            String mainValueXpath = emf.getSubfieldMap().get("mainValueXpath");
            Element mainValueElement = currentElement;
            fields = mainValueXpath.split(strRegex);
            createElement(mainValueElement, mainValueXpath, metadataValue.getMainName());
        }

        if (StringUtils.isNotBlank(metadataValue.getSubName())) {
            String subValueXpath = emf.getSubfieldMap().get("subValueXpath");
            Element subValueElement = currentElement;
            fields = subValueXpath.split(strRegex);
            createElement(subValueElement, subValueXpath, metadataValue.getSubName());
        }

        if (StringUtils.isNotBlank(metadataValue.getPartName())) {
            String partValueXpath = emf.getSubfieldMap().get("partValueXpath");
            Element partValueElement = currentElement;
            fields = partValueXpath.split(strRegex);
            createElement(partValueElement, partValueXpath, metadataValue.getPartName());
        }

        // get element for id
        if (StringUtils.isNotBlank(metadataValue.getAuthorityValue()) && !"null".equals(metadataValue.getAuthorityValue())) {
            Element idElement = currentElement;
            String idXpath = emf.getSubfieldMap().get("authorityValueXpath");
            createElement(idElement, idXpath, metadataValue.getAuthorityValue());
        }
    }

    private void createEadXmlPersonField(Element xmlElement, boolean isMainElement, IMetadataField emf, IFieldValue metadataValue,
            Element xmlRootElement) {
        if (StringUtils.isBlank(emf.getXpath())) {
            // don't export internal fields
            return;
        }

        if (StringUtils.isBlank(metadataValue.getFirstname()) && StringUtils.isBlank(metadataValue.getLastname())) {
            // don't export empty fields
            return;
        }
        // create person root element
        Element currentElement = xmlElement;
        String xpath = getXpath(isMainElement, emf);
        String strRegex = "/(?=[^\\]]*(?:\\[|$))";
        String[] fields = xpath.split(strRegex);
        for (String field : fields) {
            field = field.trim();
            if (".".equals(field)) {
                // do nothing
            }
            // check if its an element or attribute
            else if (field.startsWith("@")) {
                field = field.substring(1);
                // create attribute on current element
                // duplicate current element if attribute is not empty
                if (namespaces.getXmlAttributeValue(currentElement, field) != null) {
                    Element duplicate = new Element(currentElement.getName(), config().getNameSpaceWrite());
                    for (Attribute attr : currentElement.getAttributes()) {
                        // field may be a prefixed name like xlink:href, compare against both spellings
                        if (!attr.getQualifiedName().equals(field) && !attr.getName().equals(field)) {
                            duplicate.setAttribute(attr.getName(), attr.getValue(), attr.getNamespace());
                        }
                    }
                    currentElement.getParent().addContent(duplicate);
                    currentElement = duplicate;
                }
            } else {
                currentElement = findElement(field, currentElement);
            }
        }

        // sub element for firstname
        if (StringUtils.isNotBlank(metadataValue.getFirstname())) {
            String firstnameXpath = emf.getSubfieldMap().get("firstnameXpath");
            Element firstnameElement = currentElement;
            fields = firstnameXpath.split(strRegex);
            createElement(firstnameElement, firstnameXpath, metadataValue.getFirstname());
        }

        // sub element for lastname
        if (StringUtils.isNotBlank(metadataValue.getLastname())) {
            Element lastnameElement = currentElement;
            String lastnameXpath = emf.getSubfieldMap().get("lastnameXpath");
            fields = lastnameXpath.split(strRegex);
            createElement(lastnameElement, lastnameXpath, metadataValue.getLastname());

        }

        // get element for id
        if (StringUtils.isNotBlank(metadataValue.getAuthorityValue()) && !"null".equals(metadataValue.getAuthorityValue())) {
            Element idElement = currentElement;
            String idXpath = emf.getSubfieldMap().get("authorityValueXpath");
            createElement(idElement, idXpath, metadataValue.getAuthorityValue());
        }
    }

    private void createEadXmlField(Element xmlElement, boolean isMainElement, IMetadataField emf, IFieldValue metadataValue,
            Element xmlRootElement) {
        if (StringUtils.isBlank(emf.getXpath())) {
            // don't export internal fields
            return;
        }

        Element currentElement = xmlElement;
        String xpath = getXpath(isMainElement, emf);

        if (xpath.contains("ead:control/")) {
            currentElement = xmlRootElement;
        }
        String value = metadataValue.getValuesForXmlExport();
        currentElement = createElement(currentElement, xpath, value);
        if (StringUtils.isNotBlank(metadataValue.getAuthorityType())
                && StringUtils.isNotBlank(metadataValue.getAuthorityValue())) {
            currentElement.setAttribute("SOURCE", metadataValue.getAuthorityType());
            currentElement.setAttribute("AUTHFILENUMBER", metadataValue.getAuthorityValue());
        }
    }

    public Element createElement(Element currentElement, String xpath, String value) {

        // split xpath on URL_SEPARATOR, unless within square brackets
        String strRegex = "/(?=[^\\]]*(?:\\[|$))";
        String[] fields = xpath.split(strRegex);
        boolean written = false;
        for (String field : fields) {
            field = field.trim();

            // ignore .
            if (".".equals(field)) {
                // do nothing
            }
            // check if its an element or attribute
            else if (field.startsWith("@")) {
                field = field.substring(1);
                // create attribute on current element
                // duplicate current element if attribute is not empty
                if (namespaces.getXmlAttributeValue(currentElement, field) != null) {
                    Element duplicate = new Element(currentElement.getName(), config().getNameSpaceWrite());
                    for (Attribute attr : currentElement.getAttributes()) {
                        // field may be a prefixed name like xlink:href, compare against both spellings
                        if (!attr.getQualifiedName().equals(field) && !attr.getName().equals(field)) {
                            duplicate.setAttribute(attr.getName(), attr.getValue(), attr.getNamespace());
                        }
                    }
                    currentElement.getParent().addContent(duplicate);
                    currentElement = duplicate;
                }

                namespaces.setXmlAttribute(currentElement, field, value);
                written = true;
            } else {
                currentElement = findElement(field, currentElement);
            }
        }
        if (!written) {
            // duplicate current element if not empty
            if (StringUtils.isNotBlank(currentElement.getText()) || !currentElement.getChildren().isEmpty()) {
                Element duplicate = new Element(currentElement.getName(), config().getNameSpaceWrite());
                for (Attribute attr : currentElement.getAttributes()) {
                    duplicate.setAttribute(attr.getName(), attr.getValue(), attr.getNamespace());
                }

                if (!currentElement.getChildren().isEmpty()) {
                    for (Element child : currentElement.getChildren()) {
                        Element duplicateChild = new Element(child.getName(), config().getNameSpaceWrite());
                        duplicateChild.setText(child.getText());
                        duplicate.addContent(duplicateChild);
                    }
                }

                currentElement.getParent().addContent(duplicate);
                currentElement = duplicate;
            }

            currentElement.setText(value);

        }
        return currentElement;
    }

    private Element findElement(String field, Element currentElement) {
        // remove namespace

        field = field.replace("ead:", "");

        String conditions = null;
        if (field.contains("[")) {
            conditions = field.substring(field.indexOf("["));
            field = field.substring(0, field.indexOf("["));
        }

        // check if element exists, re-use if possible
        Element element = currentElement.getChild(field, config().getNameSpaceWrite());
        if (element == null) {
            element = createXmlElement(currentElement, field, conditions);
        } else if (conditions != null) {
            // check if conditions are fulfilled
            String[] conditionArray = conditions.split("\\[");
            // add each condition
            boolean conditionsMatch = true;
            for (String condition : conditionArray) {
                if (StringUtils.isBlank(condition)) {
                    // do nothing, no condition is given
                } else if (condition.trim().startsWith("not")) {
                    int start = condition.indexOf("(");
                    int end = condition.indexOf(")");
                    condition = condition.substring(start + 2, end);
                    if (condition.contains("=")) {
                        // [not(@type='abc')]
                        String value = namespaces.getXmlAttributeValue(element, condition.substring(0, condition.indexOf("=")));
                        if (StringUtils.isNotBlank(value) && value.equals(condition.substring(condition.indexOf("=") + 1).replace("'", ""))) {
                            conditionsMatch = false;
                        }
                    } else {
                        // [not(@type)]
                        String value = namespaces.getXmlAttributeValue(element, condition);
                        if (StringUtils.isNotBlank(value)) {
                            conditionsMatch = false;
                        }
                    }
                    continue;
                } else if (condition.contains("]")) {
                    condition = condition.substring(1, condition.lastIndexOf("]"));
                } else {
                    condition = condition.substring(1);
                }
                condition = condition.trim();
                if (condition.contains("=")) {
                    String value = namespaces.getXmlAttributeValue(element, condition.substring(0, condition.indexOf("=")));
                    if (StringUtils.isBlank(value) || !value.equals(condition.substring(condition.indexOf("=") + 1).replace("'", ""))) {
                        conditionsMatch = false;
                    }
                } else {
                    String value = namespaces.getXmlAttributeValue(element, condition);
                    if (StringUtils.isBlank(value)) {
                        conditionsMatch = false;
                    }
                }
            }
            // if not create new element
            if (!conditionsMatch) {
                element = createXmlElement(currentElement, field, conditions);
            }
        }
        currentElement = element;
        return currentElement;
    }

    private String getXpath(boolean isMainElement, IMetadataField emf) {
        String xpath = emf.getXpath();
        if (xpath.endsWith("[1]")) {
            xpath = xpath.replace("[1]", "");
        }
        if (xpath.matches("\\(.+\\|.*\\)")) {
            String[] parts = xpath.substring(1, xpath.lastIndexOf(")")).split("\\|");

            for (String part : parts) {
                if (isMainElement) {
                    if (part.contains("archdesc") || part.contains("eadheader")) {
                        xpath = part;
                    }
                } else if (!part.contains("archdesc") && !part.contains("eadheader")) {
                    xpath = part;
                }
            }
        }
        return xpath;
    }

    private Element createXmlElement(Element currentElement, String field, String conditions) {
        Element element = new Element(field, config().getNameSpaceWrite());
        currentElement.addContent(element);
        if (conditions != null) {
            String[] conditionArray = conditions.split("\\[");
            // add each condition
            for (String condition : conditionArray) {
                if (StringUtils.isBlank(condition) || condition.trim().startsWith("not")) {
                    continue;
                }

                boolean boAttribute = condition.startsWith("@");
                //is it an attribute or a subelement?
                if (boAttribute) {

                    if (condition.contains("]")) {
                        condition = condition.substring(1, condition.lastIndexOf("]"));
                    } else {
                        condition = condition.substring(1);
                    }
                    condition = condition.trim();

                    String[] attr = condition.split("=");
                    if (attr.length > 1) {
                        namespaces.setXmlAttribute(element, attr[0], attr[1].replace("'", ""));
                    }

                } else {

                    if (condition.contains("]")) {
                        condition = condition.substring(0, condition.lastIndexOf("]"));
                    }
                    condition = condition.trim();

                    String[] attr = condition.split("=");
                    if (attr.length > 1) {
                        String strName = attr[1].replace("'", "");
                        Element eltChild = new Element(attr[0], config().getNameSpaceWrite());
                        eltChild.setText(strName);
                        element.addContent(eltChild);
                    }
                }
            }

        }
        return element;
    }
}
