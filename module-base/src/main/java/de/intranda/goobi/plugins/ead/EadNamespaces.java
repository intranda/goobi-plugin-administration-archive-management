package de.intranda.goobi.plugins.ead;

import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.jdom2.Element;
import org.jdom2.Namespace;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import lombok.extern.log4j.Log4j2;

/**
 * The namespaces that are needed to read and write ead files: the one that is configured plus the ones that are declared in the ead file that was
 * parsed last. Shared by the import and the export of ead files.
 */
@Log4j2
public class EadNamespaces {

    /* namespaces ead uses next to its own, needed to write prefixed attributes when no ead file was parsed before */
    private static final Map<String, Namespace> EAD_COMPANION_NAMESPACES = Map.of(
            "xlink", Namespace.getNamespace("xlink", "http://www.w3.org/1999/xlink"),
            "xsi", Namespace.getNamespace("xsi", "http://www.w3.org/2001/XMLSchema-instance"));

    private final ArchiveManagementConfiguration configuration;

    /* namespaces used to compile the configured xpaths, collected from the root element of the parsed ead file */
    private Namespace[] xPathNamespaces;

    /**
     * @param configuration the configuration whose namespace eadNamespaceRead is used, asked for every time as the configuration can be read again
     */
    public EadNamespaces(ArchiveManagementConfiguration configuration) {
        this.configuration = configuration;
    }

    /**
     * Take over the namespaces that are declared on the root element of an ead file that is about to be parsed.
     *
     * @param eadElement root element of the ead file
     */
    public void initialize(Element eadElement) {
        xPathNamespaces = collectNamespaces(eadElement);
    }

    /**
     * Collect all namespaces that can be used within the configured xpaths: the namespace configured in eadNamespaceRead plus every prefixed
     * namespace that is declared on the root element of the ead file. This way xpaths can address namespaces like xlink without configuring them
     * separately.
     *
     * The configured namespace always wins, as its prefix is the one used in the configured xpaths. Namespaces without a prefix are skipped, xpath
     * always resolves an unprefixed name against the empty namespace and jdom rejects any attempt to redefine it.
     */
    private Namespace[] collectNamespaces(Element eadElement) {
        Map<String, Namespace> namespaces = new LinkedHashMap<>();
        Namespace configured = configuration.getNameSpaceRead();
        namespaces.put(configured.getPrefix(), configured);
        if (eadElement != null) {
            for (Namespace ns : eadElement.getNamespacesInScope()) {
                if (StringUtils.isBlank(ns.getPrefix())) {
                    continue;
                }
                namespaces.putIfAbsent(ns.getPrefix(), ns);
            }
        }
        if (log.isDebugEnabled()) {
            log.debug("using namespaces {} for xpath evaluation", namespaces.keySet());
        }
        return namespaces.values().toArray(new Namespace[0]);
    }

    /**
     * namespaces to use when compiling the configured xpaths, initialized from the ead file in {@link #initialize(Element)}
     *
     * @return the namespaces, the configured read namespace if no file was read yet
     */
    public Namespace[] getXPathNamespaces() {
        if (xPathNamespaces == null) {
            return new Namespace[] { configuration.getNameSpaceRead() };
        }
        return xPathNamespaces;
    }

    /**
     * Resolve the prefix of an attribute name taken from a configured xpath, for instance the xlink of xlink:href.
     *
     * A prefix that is already declared within the document being written wins, afterwards the namespaces of the last parsed ead file are used. The
     * standard companion namespaces of ead are the last resort, as an export does not necessarily parse a file beforehand: it usually builds the
     * document from the database.
     */
    private Namespace resolveNamespace(Element element, String prefix) {
        Namespace ns = element.getNamespace(prefix);
        if (ns != null) {
            return ns;
        }
        for (Namespace known : getXPathNamespaces()) {
            if (prefix.equals(known.getPrefix())) {
                return known;
            }
        }
        return EAD_COMPANION_NAMESPACES.get(prefix);
    }

    /**
     * Set an attribute that may be given as a prefixed name like xlink:href. Jdom does not allow a colon within an attribute name, so the prefix has
     * to be turned into a namespace.
     *
     * @param element element to set the attribute on
     * @param name attribute name, optionally with a namespace prefix
     * @param value attribute value
     */
    public void setXmlAttribute(Element element, String name, String value) {
        int colon = name.indexOf(':');
        if (colon < 0) {
            element.setAttribute(name, value);
            return;
        }
        String prefix = name.substring(0, colon);
        String localName = name.substring(colon + 1);
        Namespace ns = resolveNamespace(element, prefix);
        if (ns == null) {
            log.error("Cannot write attribute {}, the namespace prefix {} is unknown. Declare it in the ead file or use an unprefixed name.", name,
                    prefix);
            return;
        }
        element.setAttribute(localName, value, ns);
    }

    /**
     * Read an attribute that may be given as a prefixed name like xlink:href, used to check xpath conditions.
     *
     * @param element element to read the attribute from
     * @param name attribute name, optionally with a namespace prefix
     * @return the attribute value or null if the attribute is missing
     */
    public String getXmlAttributeValue(Element element, String name) {
        int colon = name.indexOf(':');
        if (colon < 0) {
            return element.getAttributeValue(name);
        }
        Namespace ns = resolveNamespace(element, name.substring(0, colon));
        if (ns == null) {
            return null;
        }
        return element.getAttributeValue(name.substring(colon + 1), ns);
    }
}
