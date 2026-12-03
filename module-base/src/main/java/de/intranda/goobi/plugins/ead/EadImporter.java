package de.intranda.goobi.plugins.ead;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.INodeType;
import org.goobi.interfaces.IValue;
import org.goobi.model.CorporateValue;
import org.goobi.model.ExtendendValue;
import org.goobi.model.GroupValue;
import org.goobi.model.PersonValue;
import org.jdom2.Attribute;
import org.jdom2.Document;
import org.jdom2.Element;
import org.jdom2.Text;
import org.jdom2.filter.Filters;
import org.jdom2.xpath.XPathExpression;
import org.jdom2.xpath.XPathFactory;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.persistence.NodeInitializer;
import de.intranda.goobi.plugins.persistence.NodeSaveService;
import lombok.extern.log4j.Log4j2;

/**
 * Reads an ead file into a tree of nodes, using the xpaths of the configured fields.
 */
@Log4j2
public class EadImporter {

    private static final XPathFactory xFactory = XPathFactory.instance();

    private final Supplier<ArchiveManagementConfiguration> configuration;

    private final NodeSaveService nodeSaveService;

    private final EadNamespaces namespaces;

    /**
     * @param configuration the configuration to use, asked for every time as the configuration can be read again
     * @param nodeSaveService used to store the nodes while the file is read
     * @param namespaces the namespaces to use, they are initialized from the file that is read
     */
    public EadImporter(Supplier<ArchiveManagementConfiguration> configuration, NodeSaveService nodeSaveService, EadNamespaces namespaces) {
        this.configuration = configuration;
        this.nodeSaveService = nodeSaveService;
        this.namespaces = namespaces;
    }

    private ArchiveManagementConfiguration config() {
        return configuration.get();
    }

    /**
     * Read the root node and all of its children from an ead document.
     *
     * @param document the ead document, either an ead element or a collection that contains one
     * @param recordGroupId if given, every node is stored in this record group as soon as it was read and its metadata is released afterwards
     * @return the root node
     */
    public IEadEntry parse(Document document, Integer recordGroupId) {
        Element eadElement = null;
        Element collection = document.getRootElement();
        if ("collection".equals(collection.getName())) {
            eadElement = collection.getChild("ead", config().getNameSpaceRead());
        } else {
            eadElement = collection;
        }
        namespaces.initialize(eadElement);
        IEadEntry rootElement = parseElement(0, 0, eadElement, recordGroupId, null);
        for (INodeType type : config().getConfiguredNodes()) {
            if (type.isRootNode()) {
                rootElement.setNodeType(type);
                break;
            }
        }
        rootElement.setDisplayChildren(true);
        return rootElement;
    }

    /**
     * read the metadata for the current xml node. - create an {@link EadEntry} - execute the configured xpaths on the current node - add the metadata
     * to one of the 7 levels - check if the node has sub nodes - call the method recursively for all sub nodes
     */
    private IEadEntry parseElement(int order, int hierarchy, Element element, Integer recordGroupId, IEadEntry parent) {
        IEadEntry entry = new EadEntry(order, hierarchy);

        for (IMetadataField emf : config().getConfiguredFields()) {
            if (emf.isGroup()) {
                // find group root element
                XPathExpression<Element> engine = xFactory.compile(emf.getXpath(), Filters.element(), null, namespaces.getXPathNamespaces());
                List<IValue> groups = new ArrayList<>();
                List<Element> values = engine.evaluate(element);
                for (Element groupElement : values) {

                    GroupValue gv = new GroupValue();
                    groups.add(gv);
                    gv.setGroupName(emf.getName());
                    // for each sub element
                    for (IMetadataField sub : emf.getSubfields()) {
                        List<IValue> valueList = getValuesFromXml(groupElement, sub);
                        gv.getSubfields().put(sub.getName(), valueList);
                    }
                }
                NodeInitializer.loadGroupMetadata(entry, emf, groups);
            } else {
                List<IValue> valueList = getValuesFromXml(element, emf);
                IMetadataField toAdd = NodeInitializer.addFieldToEntry(entry, emf, valueList);
                NodeInitializer.addFieldToNode(entry, toAdd);
            }
        }

        Element eadheader = element.getChild("eadheader", config().getNameSpaceRead());

        entry.setId(element.getAttributeValue("id"));
        if (eadheader != null) {
            try {
                Element filedesc = eadheader.getChild("filedesc", config().getNameSpaceRead());
                if (filedesc != null) {
                    Element titlestmt = filedesc.getChild("titlestmt", config().getNameSpaceRead());
                    if (titlestmt != null) {
                        String titleproper = titlestmt.getChildText("titleproper", config().getNameSpaceRead());
                        entry.setLabel(titleproper);
                    }
                }
            } catch (Exception e) {
                log.error("Error while setting the label", e);
            }
        }

        // nodeType
        // get child elements
        List<Element> clist = null;
        Element archdesc = element.getChild("archdesc", config().getNameSpaceRead());
        if (archdesc != null) {
            String nodeTypeName = archdesc.getAttributeValue("localtype");
            for (INodeType nt : config().getConfiguredNodes()) {
                if (nt.getNodeName().equals(nodeTypeName)) {
                    entry.setNodeType(nt);
                }
            }
            Element dsc = archdesc.getChild("dsc", config().getNameSpaceRead());
            if (dsc != null) {
                // read process title
                List<Element> altformavailList = dsc.getChildren("altformavail", config().getNameSpaceRead());
                for (Element altformavail : altformavailList) {
                    if ("goobi_process".equals(altformavail.getAttributeValue("localtype"))) {
                        entry.setGoobiProcessTitle(altformavail.getText());
                    }
                }
                clist = dsc.getChildren("c", config().getNameSpaceRead());
            }

        } else {
            String nodeTypeName = element.getAttributeValue("otherlevel");
            if (StringUtils.isBlank(nodeTypeName)) {
                nodeTypeName = element.getAttributeValue("level");
            }
            for (INodeType nt : config().getConfiguredNodes()) {
                if (nt.getNodeName().equals(nodeTypeName)) {
                    entry.setNodeType(nt);
                }
            }
            List<Element> altformavailList = element.getChildren("altformavail", config().getNameSpaceRead());
            for (Element altformavail : altformavailList) {
                if ("goobi_process".equals(altformavail.getAttributeValue("localtype"))) {
                    entry.setGoobiProcessTitle(altformavail.getText());
                }
            }
        }
        if (entry.getNodeType() == null) {
            entry.setNodeType(config().getConfiguredNodes().get(0));
        }
        // generate new id, if id is null
        if (entry.getId() == null) {
            entry.setId("id_" + UUID.randomUUID());
        }

        entry.calculateFingerprint();

        if (parent != null) {
            entry.setParentNode(parent);
        }

        if (recordGroupId != null) {
            // save current node
            nodeSaveService.save(recordGroupId, entry);
            // clear saved metadata to reduce memory usage
            entry.getIdentityStatementAreaList().clear();
            entry.getContextAreaList().clear();
            entry.getContentAndStructureAreaAreaList().clear();
            entry.getAccessAndUseAreaList().clear();
            entry.getAlliedMaterialsAreaList().clear();
            entry.getNotesAreaList().clear();
            entry.getDescriptionControlAreaList().clear();
        }

        if (clist == null) {
            clist = element.getChildren("c", config().getNameSpaceRead());
        }
        if (clist != null) {
            int subOrder = 0;
            int subHierarchy = hierarchy + 1;
            for (Element c : clist) {

                IEadEntry child = parseElement(subOrder, subHierarchy, c, recordGroupId, entry);
                entry.addSubEntry(child);
                subOrder++;
            }
        }

        return entry;
    }

    private List<IValue> getValuesFromXml(Element element, IMetadataField emf) {
        List<IValue> valueList = new ArrayList<>();
        if ("text".equalsIgnoreCase(emf.getXpathType())) {
            XPathExpression<Text> engine = xFactory.compile(emf.getXpath(), Filters.text(), null, namespaces.getXPathNamespaces());
            List<Text> values = engine.evaluate(element);
            if (emf.isRepeatable()) {
                for (Text value : values) {
                    String stringValue = value.getValue();
                    valueList.add(new ExtendendValue(emf.getName(), stringValue, null, null));
                }
            } else if (!values.isEmpty()) {
                Text value = values.get(0);
                String stringValue = value.getValue();
                valueList.add(new ExtendendValue(emf.getName(), stringValue, null, null));
            }
        } else if ("attribute".equalsIgnoreCase(emf.getXpathType())) {
            XPathExpression<Attribute> engine = xFactory.compile(emf.getXpath(), Filters.attribute(), null, namespaces.getXPathNamespaces());
            List<Attribute> values = engine.evaluate(element);

            if (emf.isRepeatable()) {
                for (Attribute value : values) {
                    String stringValue = value.getValue();
                    valueList.add(new ExtendendValue(emf.getName(), stringValue, null, null));
                }
            } else if (!values.isEmpty()) {
                Attribute value = values.get(0);
                String stringValue = value.getValue();
                valueList.add(new ExtendendValue(emf.getName(), stringValue, null, null));
            }
        } else if ("person".equals(emf.getFieldType())) {
            XPathExpression<Element> engine = xFactory.compile(emf.getXpath(), Filters.element(), null, namespaces.getXPathNamespaces());
            List<Element> values = engine.evaluate(element);
            if (emf.isRepeatable()) {
                for (Element value : values) {
                    PersonValue pv = getPersonFromElement(emf, value);
                    if (pv != null) {
                        valueList.add(pv);
                    }
                }
            } else {
                Element value = values.get(0);
                PersonValue pv = getPersonFromElement(emf, value);
                if (pv != null) {
                    valueList.add(pv);
                }
            }
        } else if ("corporate".equals(emf.getFieldType())) {
            XPathExpression<Element> engine = xFactory.compile(emf.getXpath(), Filters.element(), null, namespaces.getXPathNamespaces());
            List<Element> values = engine.evaluate(element);
            if (emf.isRepeatable()) {
                for (Element value : values) {
                    CorporateValue pv = getCorporateFromElement(emf, value);
                    if (pv != null) {
                        valueList.add(pv);
                    }
                }
            } else {
                Element value = values.get(0);
                CorporateValue pv = getCorporateFromElement(emf, value);
                if (pv != null) {
                    valueList.add(pv);
                }
            }
        } else {
            XPathExpression<Element> engine = xFactory.compile(emf.getXpath(), Filters.element(), null, namespaces.getXPathNamespaces());
            List<Element> values = engine.evaluate(element);
            if (emf.isRepeatable()) {
                for (Element value : values) {
                    String authorityType = value.getAttributeValue("SOURCE");
                    String authorityValue = value.getAttributeValue("AUTHFILENUMBER");
                    String stringValue = value.getValue();
                    valueList.add(new ExtendendValue(emf.getName(), stringValue, authorityType, authorityValue));
                }
            } else if (!values.isEmpty()) {
                Element value = values.get(0);
                String authorityType = value.getAttributeValue("SOURCE");
                String authorityValue = value.getAttributeValue("AUTHFILENUMBER");
                String stringValue = value.getValue();
                valueList.add(new ExtendendValue(emf.getName(), stringValue, authorityType, authorityValue));
            }
        }
        return valueList;
    }

    private PersonValue getPersonFromElement(IMetadataField field, Element element) {
        List<String> lastnameValues =
                getValuesFromElement(field.getSubfieldMap().get("lastnameXpathType"), field.getSubfieldMap().get("lastnameXpath"), element);
        List<String> firstnameValues =
                getValuesFromElement(field.getSubfieldMap().get("firstnameXpathType"), field.getSubfieldMap().get("firstnameXpath"), element);
        List<String> idValues = getValuesFromElement(field.getSubfieldMap().get("authorityValueXpathType"),
                field.getSubfieldMap().get("authorityValueXpath"), element);
        String lastname = null;
        String firstname = null;
        String id = null;
        if (!lastnameValues.isEmpty()) {
            lastname = lastnameValues.get(0);
        }
        if (!firstnameValues.isEmpty()) {
            firstname = firstnameValues.get(0);
        }
        String idType = "";
        if (!idValues.isEmpty()) {
            id = idValues.get(0);
            if (id.contains("gnd")) {
                idType = "gnd";
            } else if (id.contains("viaf")) {
                idType = "viaf";
            } else {
                idType = "-";
            }
        }
        if (StringUtils.isNotBlank(firstname) || StringUtils.isNotBlank(lastname)) {
            return new PersonValue(field.getName(), firstname, lastname, idType, id);
        }
        return null;
    }

    private CorporateValue getCorporateFromElement(IMetadataField field, Element element) {

        List<String> mainValues =
                getValuesFromElement(field.getSubfieldMap().get("mainValueXpathType"), field.getSubfieldMap().get("mainValueXpath"), element);
        List<String> subnameValues =
                getValuesFromElement(field.getSubfieldMap().get("subValueXpathType"), field.getSubfieldMap().get("subValueXpath"), element);
        List<String> partnameValues =
                getValuesFromElement(field.getSubfieldMap().get("partValueXpathType"), field.getSubfieldMap().get("partValueXpath"), element);

        List<String> idValues = getValuesFromElement(field.getSubfieldMap().get("authorityValueXpathType"),
                field.getSubfieldMap().get("authorityValueXpath"), element);

        String mainName = null;
        String subName = null;
        String partName = null;
        String id = null;
        if (!mainValues.isEmpty()) {
            mainName = mainValues.get(0);
        }
        if (!subnameValues.isEmpty()) {
            subName = subnameValues.get(0);
        }
        if (!partnameValues.isEmpty()) {
            partName = partnameValues.get(0);
        }

        String idType = "";
        if (!idValues.isEmpty()) {
            id = idValues.get(0);
            if (id.contains("gnd")) {
                idType = "gnd";
            } else if (id.contains("viaf")) {
                idType = "viaf";
            } else {
                idType = "-";
            }
        }
        if (StringUtils.isNotBlank(mainName)) {
            return new CorporateValue(field.getName(), mainName, subName, partName, idType, id);
        }
        return null;
    }

    private List<String> getValuesFromElement(String xpathType, String xpath, Element element) {
        List<String> answer = new ArrayList<>();

        if ("text".equalsIgnoreCase(xpathType)) {
            XPathExpression<Text> engine =
                    xFactory.compile(xpath, Filters.text(), null, namespaces.getXPathNamespaces());
            List<Text> values = engine.evaluate(element);
            for (Text value : values) {
                String stringValue = value.getValue();
                answer.add(stringValue);
            }
        } else if ("attribute".equalsIgnoreCase(xpathType)) {
            XPathExpression<Attribute> engine =
                    xFactory.compile(xpath, Filters.attribute(), null, namespaces.getXPathNamespaces());
            List<Attribute> values = engine.evaluate(element);
            for (Attribute val : values) {
                String stringValue = val.getValue();
                answer.add(stringValue);
            }
        } else {
            XPathExpression<Element> engine = xFactory.compile(xpath, Filters.element(), null, namespaces.getXPathNamespaces());
            List<Element> values = engine.evaluate(element);
            for (Element val : values) {
                String stringValue = val.getValue();
                answer.add(stringValue);
            }
        }
        return answer;
    }
}
