package de.intranda.goobi.plugins.process;

import java.io.IOException;
import java.io.Serializable;

import org.apache.commons.lang3.StringUtils;
import org.goobi.beans.Process;
import org.goobi.interfaces.IEadEntry;

import de.sub.goobi.helper.exceptions.SwapException;
import de.sub.goobi.metadaten.MetadatenHelper;
import de.sub.goobi.persistence.managers.ProcessManager;
import lombok.extern.log4j.Log4j2;
import ugh.dl.Fileformat;
import ugh.dl.Prefs;
import ugh.exceptions.UGHException;

/**
 * Connects a node with the process it is linked to: reads and writes the metadata file of the process and creates new processes for nodes. How the
 * metadata of a node is mapped is the business of the node itself, see {@link IEadEntry#writeMetadata}, {@link IEadEntry#readMetadata} and
 * {@link IEadEntry#fillFileformat}. This class is the only place of the node handling that knows about processes of the workflow.
 */
@Log4j2
public class ProcessMetadataSync implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Copy the metadata of the node into its process. If the process contains sub elements of child nodes, their metadata is copied as well. Nothing
     * happens if the node is not linked to a process. If the linked process does not exist anymore, the link is removed from the node.
     *
     * @param node the node linked to the process
     */
    public void updateProcessWithNodeMetadata(IEadEntry node) {
        Process process = loadProcess(node);
        if (process == null) {
            return;
        }
        try {
            Fileformat ff = process.readMetadataFile();
            Prefs prefs = process.getRegelsatz().getPreferences();
            node.writeMetadata(prefs, ff.getDigitalDocument());
            process.writeMetadataFile(ff);
        } catch (IOException | SwapException | UGHException e) {
            log.error(e);
        }
    }

    /**
     * Import the metadata of the process into the node. If the process contains sub elements of child nodes, their metadata is imported into the
     * child nodes as well. Nothing happens if the node is not linked to a process. If the linked process does not exist anymore, the link is removed
     * from the node.
     *
     * @param node the node linked to the process
     */
    public void updateNodeWithProcessMetadata(IEadEntry node) {
        Process process = loadProcess(node);
        if (process == null) {
            return;
        }
        try {
            Fileformat ff = process.readMetadataFile();
            Prefs prefs = process.getRegelsatz().getPreferences();
            node.readMetadata(prefs, ff.getDigitalDocument().getLogicalDocStruct());
        } catch (UGHException | IOException | SwapException e) {
            log.error(e);
        }
    }

    /**
     * Create the file format for a new process of the node, based on the ruleset and project of the process template.
     *
     * @param node the node to create the process for
     * @param processTemplate the process template
     * @return the filled file format
     */
    public Fileformat createFileformat(IEadEntry node, Process processTemplate) {
        Prefs prefs = processTemplate.getRegelsatz().getPreferences();
        Fileformat fileformat =
                MetadatenHelper.getFileformatByName(processTemplate.getProjekt().getFileFormatInternal(), processTemplate.getRegelsatz());
        node.fillFileformat(fileformat, prefs);
        return fileformat;
    }

    private Process loadProcess(IEadEntry node) {
        if (StringUtils.isBlank(node.getGoobiProcessTitle())) {
            return null;
        }
        Process process = ProcessManager.getProcessByExactTitle(node.getGoobiProcessTitle());
        if (process == null) {
            // process doesn't exist anymore, remove link and continue
            node.setGoobiProcessTitle("");
            return null;
        }
        return process;
    }
}
