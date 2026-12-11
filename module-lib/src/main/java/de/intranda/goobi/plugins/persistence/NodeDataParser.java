package de.intranda.goobi.plugins.persistence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IValue;
import org.goobi.model.CorporateValue;
import org.goobi.model.ExtendendValue;
import org.goobi.model.GroupValue;
import org.goobi.model.PersonValue;

/**
 * Reads the metadata of a node from the xml-like string that is stored with the node. Pure string parsing without any database access.
 */
public final class NodeDataParser {

    private NodeDataParser() {
    }

    // $1 = metadata name, $2=authority type, $3 = authority value, $4 = metadata value
    private static final Pattern METADATA_PATTERN = Pattern.compile("<([^<\\/ ]+?)(?: source=\'(.*)\' value=\'(.+?)\')?>([^<]+)<\\/[^<]+?>");

    // $1 = group name
    // \w\W is needed because '.' does not include newline
    private static final Pattern GROUP_PATTERN = Pattern.compile("<group name=\'(.*?)\'>[\\w\\W]*?<\\/group>"); //NOSONAR

    // $1 = metadata name, $2=authority type, $3 = authority value, $4 = metadata value
    private static final Pattern SUBFIELD_PATTERN = Pattern.compile("<field name=\'(.*?)\'(?: source=\'(.*)\' value=\'(.+?)\')?>([^<]*)<\\/field>");

    // $1 = metadata name, $2= firstname, $3=lastname, $4=authority type, $5 = authority value
    private static final Pattern PERSON_PATTERN =
            Pattern.compile("<person name=\'(.*?)\' firstname=\'(.*?)\' lastname=\'(.*?)\'(?: source=\'(.*?)\' value=\'(.+?)\')? \\/>");

    // $1=metadata name, $2=main value, $3=sub value, $4=number, order $5=authority type, $6=authority value
    private static final Pattern CORPORATE_PATTERN =
            Pattern.compile(
                    "<corporate name=\'(.*?)\' mainvalue=\'(.*?)\' subvalue=\'(.*?)\' number=\'(.*?)\'(?: source=\'(.+?)\' value=\'(.+?)\')? \\/>");

    /**
     * Convert the stored metadata string of a node into a map of metadata values, keyed by metadata name.
     *
     * @param data the stored metadata of a node, may be blank
     * @return the values by metadata name, never null
     */
    public static Map<String, List<IValue>> parse(String data) {
        Map<String, List<IValue>> metadataMap = new HashMap<>();
        if (StringUtils.isNotBlank(data)) {
            String xml = data.replace("<xml>", "").replace("</xml>", "");
            for (Matcher m = METADATA_PATTERN.matcher(xml); m.find();) {
                MatchResult mr = m.toMatchResult();
                String metadata = mr.group(1);
                String authorityType = mr.group(2);
                String authorityValue = mr.group(3);
                String value = mr.group(4);
                List<IValue> values = metadataMap.getOrDefault(metadata, new ArrayList<>());
                values.add(new ExtendendValue(metadata, value.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("''", "'"),
                        authorityType,
                        authorityValue));
                metadataMap.put(metadata, values);
            }

            for (Matcher m = PERSON_PATTERN.matcher(xml); m.find();) {
                MatchResult mr = m.toMatchResult();
                String metadata = mr.group(1);
                String firstname = mr.group(2);
                String lastname = mr.group(3);
                String authorityType = mr.group(4);
                String authorityValue = mr.group(5);
                List<IValue> values = metadataMap.getOrDefault(metadata, new ArrayList<>());
                values.add(new PersonValue(metadata, firstname.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("''", "'"),
                        lastname.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("''", "'"), authorityType, authorityValue));
                metadataMap.put(metadata, values);
            }

            for (Matcher m = CORPORATE_PATTERN.matcher(xml); m.find();) {
                MatchResult mr = m.toMatchResult();
                String metadata = mr.group(1);
                String mainValue = mr.group(2);
                String subValue = mr.group(3);
                String orderValue = mr.group(4);
                String authorityType = mr.group(5);
                String authorityValue = mr.group(6);
                List<IValue> values = metadataMap.getOrDefault(metadata, new ArrayList<>());

                values.add(new CorporateValue(metadata, mainValue.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("''", "'"),
                        subValue.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("''", "'"),
                        orderValue.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("''", "'"), authorityType,
                        authorityValue));
                metadataMap.put(metadata, values);
            }

            for (Matcher m = GROUP_PATTERN.matcher(xml); m.find();) {

                MatchResult mr = m.toMatchResult();
                String group = mr.group();
                String groupName = mr.group(1);
                List<IValue> values = metadataMap.getOrDefault(groupName, new ArrayList<>());

                GroupValue gv = new GroupValue();
                gv.setGroupName(groupName);
                values.add(gv);
                for (Matcher subFields = SUBFIELD_PATTERN.matcher(group); subFields.find();) {
                    MatchResult sub = subFields.toMatchResult();
                    String metadata = sub.group(1);
                    String authorityType = sub.group(2);
                    String authorityValue = sub.group(3);
                    String value = sub.group(4);
                    // TODO person, corporate
                    List<IValue> subvalues = gv.getSubfields().getOrDefault(metadata, new ArrayList<>());
                    subvalues.add(new ExtendendValue(metadata,
                            value.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("''", "'"), authorityType,
                            authorityValue));
                    gv.getSubfields().put(metadata, subvalues);
                }
                metadataMap.put(groupName, values);
            }

        }
        return metadataMap;
    }

}
