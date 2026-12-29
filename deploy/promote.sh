#!/usr/bin/env bash
# For an isolated staging host, after a verified backup and migration rehearsal.
set -euo pipefail
[[ $# == 2 && -f "$1" && "$2" =~ ^[a-f0-9]{64}$ ]] || { echo 'Usage: promote.sh artifact.jar expected-sha256' >&2; exit 2; }
[[ "$EUID" == 0 && -f /etc/dukaankhata/staging.env ]] || { echo 'Staging setup required' >&2; exit 2; }
root=/opt/dukaankhata
cd_path="$root/releases"
install -d -m 0755 "$cd_path"
exec 9>"$root/.promote.lock"
flock -n 9 || exit 3
tmp=$(mktemp "$cd_path/incoming.XXXXXXXX")
trap 'rm -f "$tmp" "$root/.next-jar"' EXIT
install -m 0644 "$1" "$tmp"
[[ "$(sha256sum "$tmp" | cut -d' ' -f1)" == "$2" ]] || { echo 'Checksum mismatch' >&2; exit 4; }
jar="$cd_path/$2.jar"
mv -f "$tmp" "$jar"
previous=$(readlink -f "$root/current.jar" || true)
switch_to() {
    ln -sfn "$1" "$root/.next-jar" && mv -Tf "$root/.next-jar" "$root/current.jar" || return 1
    systemctl reset-failed dukaankhata.service 2>/dev/null || true
    systemctl restart dukaankhata.service || return 1
    for n in {1..40}; do
        sleep 3
        if systemctl is-active --quiet dukaankhata.service && python3 "$root/health.py"; then return 0; fi
    done
    return 1
}
if switch_to "$jar"; then
    echo "Healthy staging artifact $2"
    exit 0
fi
systemctl stop dukaankhata.service
echo 'Health failed. No database rollback was performed.' >&2
if [[ "${DK_SCHEMA_COMPATIBLE:-no}" == yes && "$previous" == "$cd_path/"*.jar && -f "$previous" && "$previous" != "$jar" ]]; then
    switch_to "$previous" || { systemctl stop dukaankhata.service; exit 6; }
    echo 'Previous compatible artifact restarted' >&2
fi
exit 5
