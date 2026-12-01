#!/usr/bin/env bash
# Trigger dev-probe actions in the trial IDE: tools/act.sh popup | dialog | close | openlong | scroll | bench | repaint | light | dark | dump | keys
TRIAL=${LIQUID_TRIAL:-/tmp/jetbrains-liquid-trial}
for a in "$@"; do touch "$TRIAL/$a.act"; sleep 2.6; done
