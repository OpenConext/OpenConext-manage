import {describe, expect, it} from 'vitest';
import {AutoFormat} from "../../utils/AutoformatPolicy";

const attribute = {name: "urn:mace:dir:attribute-def:eduPersonAffiliation", value: "staff", groupID: 0};
const cidrNotations = [{ipAddress: "192.168.1.0", prefix: 24}, {ipAddress: "10.0.0.0", prefix: 8}];

describe('AutoformatPolicy', () => {
    it("regular policy with attributes and IP ranges", () => {
        const description = AutoFormat.description(
            {type: "reg", attributes: [attribute], cidrNotations: cidrNotations, allAttributesMustMatch: true},
            ["IdP"], ["SP"]);
        expect(description).toEqual("A user from 'IdP' is only allowed to access 'SP' when the user has the value " +
            "'staff' for attribute 'urn:mace:dir:attribute-def:eduPersonAffiliation' and with an IP address " +
            "in the range(s): '192.168.1.0/24' or '10.0.0.0/8'");
    });

    it("regular deny policy with only IP ranges", () => {
        const description = AutoFormat.description(
            {type: "reg", attributes: [], cidrNotations: [cidrNotations[0]], denyRule: true},
            [], ["SP"]);
        expect(description).toEqual("A user is not allowed to access 'SP' when the user has an IP address " +
            "in the range(s): '192.168.1.0/24'");
    });

    it("regular policy without IP ranges is unchanged", () => {
        const description = AutoFormat.description(
            {type: "reg", attributes: [attribute], allAttributesMustMatch: false},
            [], ["SP"]);
        expect(description).toEqual("A user is only allowed to access 'SP' when the user has the value " +
            "'staff' for attribute 'urn:mace:dir:attribute-def:eduPersonAffiliation'");
    });

    it("step policy with negated IP ranges", () => {
        const description = AutoFormat.description(
            {
                type: "step",
                loas: [{
                    level: "http://loa2",
                    attributes: [],
                    negateCidrNotation: true,
                    cidrNotations: [cidrNotations[0]]
                }]
            },
            [], ["SP"]);
        expect(description).toContain("with an IP address NOT in the range(s): '192.168.1.0/24'");
    });
});
