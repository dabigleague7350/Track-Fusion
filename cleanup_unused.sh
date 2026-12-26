# One-time: puts the previous intro sound back from this repo's history.
# It has this name because it is the script the Build APK workflow runs.
dir=android/app/src/main/res/raw
now=$dir/bubble_intro.mp3
current=$(git hash-object "$now")
git fetch --quiet --unshallow origin 2>/dev/null || git fetch --quiet origin

# Newest first: the first intro sound in history that differs from today's.
for commit in $(git log --format=%H -- "$dir/bubble_intro.*"); do
  found=$(git ls-tree "$commit" -- "$dir/" | awk -v cur="$current" '$3 != cur && $4 ~ /\/bubble_intro\.[a-z0-9]+$/ {print $3, $4; exit}')
  if [ -n "$found" ]; then
    blob=${found%% *}
    path=${found#* }
    rm -f "$now"
    git cat-file blob "$blob" > "$path"
    echo "::notice::Old intro sound restored as $path (from commit $commit)"
    exit 0
  fi
done
echo "::warning::No older intro sound found in this repo's history, so it was left as it is."
