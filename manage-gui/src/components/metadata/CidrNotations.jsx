import React from "react";

import "./CidrNotations.scss";
import I18n from "../../locale/I18n";
import {Select} from "../index";
import {isEmpty, stop} from "../../utils/Utils";
import CheckBox from "../CheckBox";
import {ipInfo} from "../../api";

const ipv4Prefixes = [...Array(33).keys()].filter(i => i > 7).map(prefix => ({value: prefix, label: prefix}));
const ipv6Prefixes = [...Array(129).keys()].filter(i => i > 31 && i % 8 === 0).map(prefix => ({
    value: prefix,
    label: prefix
}));

/**
 * Editor for a list of IP ranges ({ipAddress, prefix, ipInfo}). Used for the cidrNotations of a LoA in step policies
 * (with negate) and for the top-level cidrNotations of regular policies (without negate).
 */
export default function CidrNotations({
                                          cidrNotations = [],
                                          setCidrNotations,
                                          negate,
                                          setNegate,
                                          name,
                                          className = ""
                                      }) {

    const replaceCidrNotation = (cidrIndex, newCidrNotation) => {
        const newCidrNotations = [...cidrNotations];
        newCidrNotations.splice(cidrIndex, 1, newCidrNotation);
        setCidrNotations(newCidrNotations);
        return newCidrNotations;
    }

    const addCidrNotation = e => {
        stop(e);
        setCidrNotations([...cidrNotations, {ipAddress: "", prefix: ""}]);
    }

    const removeCidrNotation = cidrIndex => {
        setCidrNotations(cidrNotations.filter((cidr, index) => index !== cidrIndex));
    }

    const validateIPAddress = (cidrNotation, cidrIndex) => {
        ipInfo(cidrNotation.ipAddress, cidrNotation.prefix).then(info => {
            const valid = !isEmpty(info.networkAddress);
            replaceCidrNotation(cidrIndex, {
                ...cidrNotation,
                invalid: !valid,
                ipInfo: valid ? info : undefined,
                prefix: valid ? info.prefix : cidrNotation.prefix
            });
        });
    };

    const cidrNotationChanged = (cidrIndex, attr, value) => {
        const newCidrNotation = {...cidrNotations[cidrIndex], [attr]: value};
        replaceCidrNotation(cidrIndex, newCidrNotation);
        if (attr === "prefix") {
            validateIPAddress(newCidrNotation, cidrIndex);
        }
    }

    const getPrefixes = cidrNotation => {
        if (cidrNotation.invalid || !cidrNotation.ipInfo || isEmpty(cidrNotation.ipInfo.networkAddress)) {
            return [];
        }
        return cidrNotation.ipInfo.ipv4 ? ipv4Prefixes : ipv6Prefixes;
    };

    const renderIpInfo = info =>
        <section className="ip-info">
            <div>
                <span className="label">{I18n.t("policies.networkAddress")}</span>
                <span>{info.networkAddress}</span>
            </div>
            <div>
                <span className="label">{I18n.t("policies.broadcastAddress")}</span>
                <span>{info.broadcastAddress}</span>
            </div>
            {info.ipv4 &&
                <div>
                    <span className="label">{I18n.t("policies.capacity")}</span>
                    <span>{parseInt(info.capacity).toLocaleString("nl")}</span>
                </div>}
        </section>;

    return (
        <div className={`cidr-notations ${className}`}>
            {(setNegate && cidrNotations.length > 0) &&
                <div className="negate">
                    <CheckBox name={name}
                              value={negate || false}
                              info={I18n.t("policies.negateCidrNotation")}
                              onChange={e => setNegate(e.target.checked)}/>
                </div>}
            {cidrNotations.map((cidrNotation, index) =>
                <div key={index}>
                    <div className="cidr-notation">
                        <input type="text"
                               value={cidrNotation.ipAddress}
                               onChange={e => cidrNotationChanged(index, "ipAddress", e.target.value)}
                               onBlur={e => {
                                   stop(e);
                                   validateIPAddress(cidrNotation, index);
                               }}
                        />
                        <span className="cidr-divider">/</span>
                        <Select
                            className="policy-cidr-prefix"
                            classNamePrefix="policy-cidr-prefix"
                            onChange={e => cidrNotationChanged(index, "prefix", e.value)}
                            value={{label: cidrNotation.prefix, value: cidrNotation.prefix}}
                            options={getPrefixes(cidrNotation)}
                            isSearchable={false}
                        />
                        <span onClick={() => removeCidrNotation(index)}>
                            <i className="fas fa-trash"/>
                        </span>
                    </div>
                    {cidrNotation.invalid &&
                        <span className="error">{I18n.t("policies.invalidCidr")}</span>}
                    {cidrNotation.ipInfo && renderIpInfo(cidrNotation.ipInfo)}
                </div>)}
            <a href="#" className="add-cidr-notation"
               onClick={addCidrNotation}>{I18n.t("policies.addIp")}</a>
        </div>
    );
}
