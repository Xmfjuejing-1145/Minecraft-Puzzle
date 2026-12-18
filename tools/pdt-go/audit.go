// Puzzle — Copyright (C) 2026 OMS Work! — AGPL-3.0-or-later + commercial license (see COMMERCIAL.md). WIP / incomplete.
package main

import (
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
)

var reImport = regexp.MustCompile(`(?m)^import\s+([\w.]+);\s*$`)
var rePatchTransform = regexp.MustCompile(`new\s+PatchTransformer\(\s*"([^"]+)"\s*,\s*([A-Za-z0-9_]+)::`)
var reToolRef = regexp.MustCompile(`tools/[A-Za-z0-9_./-]+\.(?:py|sh|go|jar)`)

type auditResult struct {
	CompatClasses int      `json:"compat_classes"`
	UnusedImports int      `json:"unused_imports_heuristic"`
	Checks        int      `json:"tools_checked"`
	Problems      int      `json:"problems"`
	Failures      []string `json:"failures"`
}

func cmdAudit(argv []string) int {
	fs := newFlagSet("audit")
	outDir := fs.String("out", filepath.Join(root, "matrix"), "output directory")
	asJSON := fs.Bool("json", false, "print JSON report to stdout")
	_ = fs.Parse(argv)

	res := runAudit()
	res.Problems = len(res.Failures)
	if err := os.MkdirAll(*outDir, 0o755); err != nil {
		fmt.Fprintf(os.Stderr, "pdt audit: mkdir: %v\n", err)
		return 1
	}
	var b strings.Builder
	b.WriteString("# PDT audit\n\n")
	fmt.Fprintf(&b, "- tools checked: %d\n", res.Checks)
	fmt.Fprintf(&b, "- compat classes: %d\n", res.CompatClasses)
	fmt.Fprintf(&b, "- unused imports (heuristic): %d\n", res.UnusedImports)
	fmt.Fprintf(&b, "- problems: %d\n\n", len(res.Failures))
	if len(res.Failures) == 0 {
		b.WriteString("- none\n")
	} else {
		for _, f := range res.Failures {
			fmt.Fprintf(&b, "- %s\n", f)
		}
	}
	report := b.String()
	if err := os.WriteFile(filepath.Join(*outDir, "audit.md"), []byte(report), 0o644); err != nil {
		fmt.Fprintf(os.Stderr, "pdt audit: write report: %v\n", err)
		return 1
	}
	if err := os.WriteFile(filepath.Join(*outDir, "audit.json"), []byte(mustJSON(res)), 0o644); err != nil {
		fmt.Fprintf(os.Stderr, "pdt audit: write json: %v\n", err)
		return 1
	}
	if *asJSON {
		fmt.Print(mustJSON(res))
	} else {
		fmt.Print(report)
	}
	if len(res.Failures) > 0 {
		return 1
	}
	return 0
}

func mustJSON(v any) string {
	jb, _ := json.MarshalIndent(v, "", "  ")
	return string(jb) + "\n"
}

func lineOfSubstring(path, needle string) int {
	data, err := os.ReadFile(path)
	if err != nil {
		return 0
	}
	for i, line := range strings.Split(strings.ReplaceAll(string(data), "\r\n", "\n"), "\n") {
		if strings.Contains(line, needle) {
			return i + 1
		}
	}
	return 0
}

func runAudit() auditResult {
	var res auditResult
	compat := filepath.Join(root, "src", "main", "java", "dev", "puzzle", "compat")
	entries, err := os.ReadDir(compat)
	if err != nil {
		res.Failures = append(res.Failures, "compat dir missing: "+err.Error())
		return res
	}
	var sources []string
	for _, e := range entries {
		if !e.IsDir() && strings.HasSuffix(e.Name(), ".java") {
			sources = append(sources, e.Name())
		}
	}
	sort.Strings(sources)
	res.CompatClasses = len(sources)
	pipelineBytes, _ := os.ReadFile(filepath.Join(compat, "CompatPatches.java"))
	pipeline := string(pipelineBytes)

	// 1. Duplicate compat registration (patch(...) / ::patch references).
	pipelinePath := filepath.Join(compat, "CompatPatches.java")
	for _, name := range sources {
		stem := strings.TrimSuffix(name, ".java")
		reCall := regexp.MustCompile(`\b` + regexp.QuoteMeta(stem) + `\.patch\(`)
		reRef := regexp.MustCompile(`\b` + regexp.QuoteMeta(stem) + `::patch\b`)
		registrations := len(reCall.FindAllString(pipeline, -1)) + len(reRef.FindAllString(pipeline, -1))
		if registrations > 1 {
			line := lineOfSubstring(pipelinePath, stem+".patch(")
			if line == 0 {
				line = lineOfSubstring(pipelinePath, stem+"::patch")
			}
			res.Failures = append(res.Failures, fmt.Sprintf("%s:%d: duplicate patch registration for %s (%d references)",
				rel(pipelinePath), line, stem, registrations))
		}
	}

	// 2. Registered PatchTransformer class references must have a source file.
	registered := map[string]bool{}
	for _, m := range rePatchTransform.FindAllStringSubmatch(pipeline, -1) {
		registered[m[2]] = true
	}
	for class := range registered {
		p := filepath.Join(compat, class+".java")
		if !fileExists(p) {
			line := lineOfSubstring(pipelinePath, class+"::")
			res.Failures = append(res.Failures, fmt.Sprintf("%s:%d: registered compat class has no source: %s.java",
				rel(pipelinePath), line, class))
		}
	}

	// 3. Unreferenced compat classes.
	var allJava strings.Builder
	allJava.WriteString(pipeline)
	extraRoots := []string{
		filepath.Join(root, "src", "main", "java"),
		filepath.Join(root, "fabric-api-shim", "src"),
		filepath.Join(root, "neoforge-shim", "src"),
		filepath.Join(root, "forge-shim", "src"),
	}
	for _, base := range extraRoots {
		_ = filepath.Walk(base, func(path string, info os.FileInfo, err error) error {
			if err != nil || info == nil || info.IsDir() || !strings.HasSuffix(info.Name(), ".java") {
				return nil
			}
			if filepath.Base(filepath.Dir(path)) == "compat" && info.Name() == "CompatPatches.java" {
				return nil
			}
			data, err := os.ReadFile(path)
			if err == nil {
				allJava.Write(data)
			}
			return nil
		})
	}
	refText := allJava.String()
	for _, name := range sources {
		stem := strings.TrimSuffix(name, ".java")
		if stem == "CompatPatches" || stem == "GeneratedClasses" {
			continue
		}
		if !strings.Contains(refText, stem) {
			res.Failures = append(res.Failures, fmt.Sprintf("%s: unreferenced compat class %s",
				rel(filepath.Join(compat, name)), stem))
		}
	}

	// 4. Unused import heuristic on compat sources.
	for _, name := range sources {
		data, err := os.ReadFile(filepath.Join(compat, name))
		if err != nil {
			continue
		}
		text := string(data)
		res.Checks++
		for _, m := range reImport.FindAllStringSubmatch(text, -1) {
			simple := m[1]
			if idx := strings.LastIndex(simple, "."); idx >= 0 {
				simple = simple[idx+1:]
			}
			if strings.Count(text, simple) <= 1 {
				res.UnusedImports++
			}
		}
	}

	// 5. Shell syntax check (bash -n) for project entry scripts and tools/**/*.sh.
	if bashBin, err := exec.LookPath("bash"); err == nil {
		var shells []string
		for _, f := range []string{"build.sh", "puzzle", "pdt", "check.sh"} {
			if p := filepath.Join(root, f); fileExists(p) {
				shells = append(shells, p)
			}
		}
		_ = filepath.Walk(filepath.Join(root, "tools"), func(path string, info os.FileInfo, err error) error {
			if err == nil && info != nil && !info.IsDir() && strings.HasSuffix(path, ".sh") {
				shells = append(shells, path)
			}
			return nil
		})
		sort.Strings(shells)
		for _, sh := range shells {
			res.Checks++
			cmd := exec.Command(bashBin, "-n", sh)
			if out, err := cmd.CombinedOutput(); err != nil {
				msg := strings.TrimSpace(string(out))
				if msg == "" {
					msg = err.Error()
				}
				lines := strings.Split(msg, "\n")
				res.Failures = append(res.Failures, fmt.Sprintf("shell syntax: %s: %s", rel(sh), strings.TrimSpace(lines[len(lines)-1])))
			}
		}
	}

	// 6. Python syntax check (ast.parse, no .pyc written) for tools/**/*.py.
	if pyBin := findPython(); pyBin != "" {
		var pyFiles []string
		_ = filepath.Walk(filepath.Join(root, "tools"), func(path string, info os.FileInfo, err error) error {
			if err == nil && info != nil && !info.IsDir() && strings.HasSuffix(path, ".py") {
				pyFiles = append(pyFiles, path)
			}
			return nil
		})
		sort.Strings(pyFiles)
		if len(pyFiles) > 0 {
			code := `import ast,sys
for p in sys.argv[1:]:
    try:
        ast.parse(open(p, encoding="utf-8").read(), filename=p)
    except SyntaxError as e:
        print(f"{p}:{e.lineno}: {e.msg}")
        sys.exit(1)
`
			args := append([]string{"-B", "-c", code}, pyFiles...)
			res.Checks += len(pyFiles)
			if out, err := exec.Command(pyBin, args...).CombinedOutput(); err != nil {
				msg := strings.TrimSpace(string(out))
				if msg == "" {
					msg = err.Error()
				}
				res.Failures = append(res.Failures, "python syntax: "+strings.ReplaceAll(msg, root+string(filepath.Separator), ""))
			}
		}
	}

	// 7. Stale references to tools/ scripts that do not exist in the repository.
	seenRef := map[string]bool{}
	scanRefs := func(path string) {
		data, err := os.ReadFile(path)
		if err != nil {
			return
		}
		res.Checks++
		for i, line := range strings.Split(strings.ReplaceAll(string(data), "\r\n", "\n"), "\n") {
			for _, ref := range reToolRef.FindAllString(line, -1) {
				if strings.ContainsAny(ref, "*$<>") {
					continue
				}
				if fileExists(filepath.Join(root, filepath.FromSlash(ref))) {
					continue
				}
				key := path + ":" + ref
				if seenRef[key] {
					continue
				}
				seenRef[key] = true
				res.Failures = append(res.Failures, fmt.Sprintf("%s:%d: missing tool reference: %s", rel(path), i+1, ref))
			}
		}
	}
	for _, f := range []string{"build.sh", "puzzle", "pdt", "check.sh"} {
		if p := filepath.Join(root, f); fileExists(p) {
			scanRefs(p)
		}
	}
	_ = filepath.Walk(filepath.Join(root, "tools"), func(path string, info os.FileInfo, err error) error {
		if err == nil && info != nil && !info.IsDir() {
			ext := strings.ToLower(filepath.Ext(path))
			if ext == ".py" || ext == ".sh" {
				scanRefs(path)
			}
		}
		return nil
	})

	// 8. gofmt check for Go PDT sources if gofmt is available.
	if gofmt, err := exec.LookPath("gofmt"); err == nil {
		pdtDir := filepath.Join(root, "tools", "pdt-go")
		if dirExists(pdtDir) {
			out, err := exec.Command(gofmt, "-l", pdtDir).Output()
			if err == nil {
				for _, line := range strings.Split(strings.TrimSpace(string(out)), "\n") {
					if line != "" {
						res.Failures = append(res.Failures, "gofmt needed: "+rel(line))
					}
				}
			}
		}
	}

	// 6. go vet check for Go PDT sources if go is available.
	if goBin, err := exec.LookPath("go"); err == nil {
		pdtDir := filepath.Join(root, "tools", "pdt-go")
		if dirExists(pdtDir) {
			cmd := exec.Command(goBin, "vet", "./...")
			cmd.Dir = pdtDir
			if out, err := cmd.CombinedOutput(); err != nil {
				lines := strings.Split(strings.TrimSpace(string(out)), "\n")
				for i, line := range lines {
					if i >= 10 {
						res.Failures = append(res.Failures, "go vet: ... (truncated)")
						break
					}
					if line != "" {
						res.Failures = append(res.Failures, "go vet: "+line)
					}
				}
				if len(lines) == 0 || strings.TrimSpace(string(out)) == "" {
					res.Failures = append(res.Failures, "go vet failed: "+err.Error())
				}
			}
		}
	}

	// Count Go PDT source files as tools checked too.
	if entries, err := os.ReadDir(filepath.Join(root, "tools", "pdt-go")); err == nil {
		for _, e := range entries {
			if !e.IsDir() && strings.HasSuffix(e.Name(), ".go") {
				res.Checks++
			}
		}
	}
	return res
}
