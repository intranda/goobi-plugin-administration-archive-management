package io.goobi.api.job;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.commons.configuration.ConfigurationException;
import org.apache.commons.configuration.XMLConfiguration;
import org.apache.commons.configuration.reloading.FileChangedReloadingStrategy;
import org.apache.commons.configuration.tree.xpath.XPathExpressionEngine;
import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IArchiveManagementAdministrationPlugin;
import org.goobi.interfaces.IEadEntry;
import org.goobi.production.enums.PluginType;
import org.goobi.production.flow.jobs.AbstractGoobiJob;
import org.goobi.production.plugin.PluginLoader;
import org.goobi.production.plugin.interfaces.IPlugin;

import de.intranda.goobi.plugins.model.RecordGroup;
import de.intranda.goobi.plugins.persistence.ArchiveRepositories;
import de.intranda.goobi.plugins.persistence.ArchiveRepository;
import de.intranda.goobi.plugins.persistence.NodeInitializer;
import de.intranda.goobi.plugins.process.ProcessMetadataSync;
import de.sub.goobi.config.ConfigurationHelper;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class UpdateProcessJob extends AbstractGoobiJob {

    private List<String> databasesToUpdate;

    @Override
    public String getJobName() {
        return "intranda_quartz_updateProcessMetadata";
    }

    @Override
    public void execute() {
        parseConfiguration();

        if (databasesToUpdate.isEmpty()) {
            return;
        }

        IPlugin p = PluginLoader.getPluginByTitle(PluginType.Administration, "intranda_administration_archive_management");
        IArchiveManagementAdministrationPlugin archive = (IArchiveManagementAdministrationPlugin) p;

        ArchiveRepository repository = ArchiveRepositories.getDefault();
        ProcessMetadataSync processMetadataSync = new ProcessMetadataSync();

        // for each configured group
        for (String databaseName : databasesToUpdate) {

            // load db
            RecordGroup db = repository.findContainerByTitle(databaseName);
            archive.getConfig().readConfiguration(databaseName);

            // load all nodes
            IEadEntry root = repository.loadTree(db.getId(), archive.getConfig().getConfiguredNodes());

            List<IEadEntry> nodes = root.getAllNodes();
            // for each node, check, if node has a process assigned
            for (IEadEntry entry : nodes) {
                // nodes stored as sub element in the process of their parent node are updated together with the parent node
                if (StringUtils.isNotBlank(entry.getGoobiProcessTitle()) && !entry.isPartOfParentProcess()) {

                    // init metadata of the node and of its ancestors, values can be inherited from them
                    for (IEadEntry nodeToInit : NodeInitializer.collectNodesToInitialize(entry)) {
                        NodeInitializer.initEadNodeWithMetadata(nodeToInit, archive.getConfig().getConfiguredFields(), repository);
                    }
                    // init metadata of the child nodes stored as sub elements in the process
                    for (IEadEntry child : entry.getChildrenForProcessCreation()) {
                        if (child.isPartOfParentProcess()) {
                            NodeInitializer.initEadNodeWithMetadata(child, archive.getConfig().getConfiguredFields(), repository);
                        }
                    }
                    // copy metadata to process
                    processMetadataSync.updateProcessWithNodeMetadata(entry);
                }
            }
        }
    }

    private void parseConfiguration() {
        // open configuration
        try {
            XMLConfiguration xmlConfig = new XMLConfiguration(
                    ConfigurationHelper.getInstance().getConfigurationFolder() + "plugin_intranda_administration_archive_management.xml");
            xmlConfig.setListDelimiter('&');
            xmlConfig.setReloadingStrategy(new FileChangedReloadingStrategy());
            xmlConfig.setExpressionEngine(new XPathExpressionEngine());

            databasesToUpdate = new ArrayList<>();
            databasesToUpdate = Arrays.asList(xmlConfig.getStringArray("/updateProcessMetadataJob/file"));

        } catch (ConfigurationException e2) {
            log.error(e2);
        }
    }
}
