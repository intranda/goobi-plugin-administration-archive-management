package de.intranda.goobi.plugins.ead;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.easymock.EasyMock;
import org.jdom2.Element;
import org.jdom2.Namespace;
import org.junit.Before;
import org.junit.Test;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;

public class EadNamespacesTest {

    private static final Namespace EAD = Namespace.getNamespace("ead", "urn:isbn:1-931666-22-9");
    private static final Namespace XLINK = Namespace.getNamespace("xlink", "http://www.w3.org/1999/xlink");

    private EadNamespaces namespaces;

    @Before
    public void setUp() {
        namespaces = new EadNamespaces(configuration(new Namespace[] { EAD }));
    }

    @Test
    public void testWithoutParsedFileOnlyTheConfiguredNamespaceIsUsed() {
        Namespace[] result = namespaces.getXPathNamespaces();

        assertEquals(1, result.length);
        assertEquals(EAD, result[0]);
    }

    @Test
    public void testPrefixedNamespacesOfTheFileAreAddedToTheConfiguredOne() {
        Element ead = new Element("ead", EAD);
        ead.addNamespaceDeclaration(XLINK);
        // a namespace without prefix cannot be used in an xpath and is left out
        ead.addNamespaceDeclaration(Namespace.getNamespace("urn:default"));

        namespaces.initialize(ead);

        List<String> prefixes = prefixes(namespaces.getXPathNamespaces());
        // the configured namespace comes first, the xml namespace is always in scope
        assertEquals("ead", prefixes.get(0));
        assertTrue(prefixes.contains("xlink"));
        assertFalse(prefixes.contains(""));
    }

    @Test
    public void testConfiguredNamespaceWinsOverTheSamePrefixInTheFile() {
        // the file uses the prefix ead for another namespace than the configured one
        Element ead = new Element("root", Namespace.getNamespace("r", "urn:root"));
        ead.addNamespaceDeclaration(Namespace.getNamespace("ead", "urn:other"));

        namespaces.initialize(ead);

        Namespace[] result = namespaces.getXPathNamespaces();
        assertEquals(EAD, result[0]);
        assertEquals(1, prefixes(result).stream().filter("ead"::equals).count());
    }

    /* a configuration whose namespace can be changed later, as when the configuration is read again */
    private static ArchiveManagementConfiguration configuration(Namespace[] current) {
        ArchiveManagementConfiguration config = EasyMock.createMock(ArchiveManagementConfiguration.class);
        EasyMock.expect(config.getNameSpaceRead()).andAnswer(() -> current[0]).anyTimes();
        EasyMock.replay(config);
        return config;
    }

    private static List<String> prefixes(Namespace[] result) {
        return Arrays.stream(result).map(Namespace::getPrefix).toList();
    }

    @Test
    public void testConfiguredNamespaceIsAskedForEveryTime() {
        Namespace[] current = { EAD };
        EadNamespaces changing = new EadNamespaces(configuration(current));
        assertEquals(EAD, changing.getXPathNamespaces()[0]);

        current[0] = Namespace.getNamespace("e", "urn:changed");

        assertEquals("e", changing.getXPathNamespaces()[0].getPrefix());
    }

    @Test
    public void testPrefixedAttributeIsWrittenWithTheKnownCompanionNamespace() {
        Element element = new Element("extref", EAD);

        namespaces.setXmlAttribute(element, "xlink:href", "http://example.org");

        assertEquals("http://example.org", element.getAttributeValue("href", XLINK));
        assertEquals("http://example.org", namespaces.getXmlAttributeValue(element, "xlink:href"));
    }

    @Test
    public void testPrefixDeclaredInTheDocumentWinsOverTheCompanionNamespace() {
        Namespace own = Namespace.getNamespace("xlink", "urn:own-xlink");
        Element element = new Element("extref", EAD);
        element.addNamespaceDeclaration(own);

        namespaces.setXmlAttribute(element, "xlink:href", "value");

        assertEquals("value", element.getAttributeValue("href", own));
        assertNull(element.getAttributeValue("href", XLINK));
    }

    @Test
    public void testUnprefixedAttributeIsWrittenAsItIs() {
        Element element = new Element("c", EAD);

        namespaces.setXmlAttribute(element, "level", "file");

        assertEquals("file", element.getAttributeValue("level"));
        assertEquals("file", namespaces.getXmlAttributeValue(element, "level"));
    }

    @Test
    public void testAttributeWithUnknownPrefixIsNotWritten() {
        Element element = new Element("c", EAD);

        namespaces.setXmlAttribute(element, "unknown:attr", "value");

        assertEquals(0, element.getAttributes().size());
        assertNull(namespaces.getXmlAttributeValue(element, "unknown:attr"));
    }
}
