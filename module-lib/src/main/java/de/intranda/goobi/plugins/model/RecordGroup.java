package de.intranda.goobi.plugins.model;

import java.io.Serializable;

import org.goobi.interfaces.IRecordGroup;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RecordGroup implements IRecordGroup, Serializable {

    private static final long serialVersionUID = 1L;

    private Integer id;
    private String title;
}
