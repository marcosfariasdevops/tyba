# Publishing on Flathub

What Flathub accepts and refuses, how to submit and maintain an app there, and how to publish a Flatpak outside Flathub. Manifest keys are in `manifest.md`, permissions in `permissions.md`, metainfo and integration in `integration.md`.

## Inclusion policy

### POLICY-01: Submit only a fully functional app, free of easily visible issues.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions that are not fully functional or have easily visible issues at the time of submission."

Listed under impermissible submissions: it will not be accepted.

### POLICY-02: Do not submit console software.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Console softwares will not be accepted. Exceptions may be given to Flatpak or Flathub related tooling."

### POLICY-03: Do not submit a minimal app: a simple script, a thin wrapper, or a web wrapper without polish and desktop integration.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions that offer very minimal functionality consisting of simple scripts, single or simple sources and/or exists as a thin wrapper or launcher around other tools will not be accepted."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Simple web wrapper applications that embed local or remote content in a web engine without providing significant polish, functionality, or meaningful desktop integration will not be accepted."

### POLICY-04: Do not submit shell, window manager or desktop environment extensions.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Shell, window manager, desktop environment extensions will not be accepted."

### POLICY-05: Do not submit an app that runs only as a tray applet.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Applications that operate exclusively as tray applets will not be accepted."

### POLICY-06: Do not submit system utilities that are generally used on the host.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "System utilities which are generally used on host will not be accepted."

### POLICY-07: Do not submit an app that works only in one desktop environment or distribution.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Applications that function only in highly specific environments such as requiring a particular desktop environment or distribution will not be accepted."

A desktop settings app may be an exception, case by case.

### POLICY-08: Make the app work without host components or a complicated post-install setup.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Applications that rely on host components or complicated post installation setups for core functionality will not be accepted."

### POLICY-09: Submit development tools, file managers, terminals and broad IDEs only if upstream submits them or commits to Flatpak support.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Unless these applications are being officially submitted by the upstream developers and/or upstream has explicitly committed to supporting Flatpak they will not be accepted."

### POLICY-10: Do not submit the same app twice, or the same app built with different toolkits, or a barely changed fork.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Multiple submissions of the same application (in terms of functionality, content, visuals, or user experience) or multiple submissions where each one is built with different frameworks or toolkits will not be accepted."

An exception needs an established userbase for each version.

### POLICY-11: Do not submit a third-party Flatpak of an app whose upstream already ships a Flatpak outside Flathub.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "If an application is provided by the upstream author or developers as a Flatpak outside of Flathub, third party submissions of it to Flathub will be rejected."

### POLICY-12: Submit Wine or other emulation-layer software only officially from upstream, with the intent to maintain it.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Windows software submissions that are using Wine or any submissions that aren't native to the Linux desktop and is using some emulation or translation layer will only be accepted if they are submitted officially by upstream with the intention of maintaining it in an official capacity."

### POLICY-13: Do not use an end-of-life runtime, extension or baseapp.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions using an end-of-life runtime, extension or baseapp will not be accepted."

### POLICY-14: Do not request the network or invasive permissions while shipping high-risk end-of-life software.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions that use high-risk, end-of-life software, such as OpenSSL 1.x, Python 2, or Qt5 WebKit, and request the network or any other invasive permissions will not be accepted."

### POLICY-15: Submit an end-of-life main application only if you can maintain it and upgrade its runtime.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions where the main application is itself end-of-life will not be accepted unless the submitter can demonstrate their ability to maintain it for the foreseeable future and perform runtime upgrades."

### POLICY-16: Do not ship insecure or harmful design: bypassed security mechanisms, insecure cryptography, exposed sensitive data, overly permissive configuration.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Applications that include insecure or harmful design choices, such as disabling or bypassing security mechanisms, using insecure cryptographic practices, exposing or accessing sensitive information, or shipping overly permissive configurations will not be accepted."

### POLICY-17: Do not use manipulative design patterns or promote real-money gambling.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions that employ unethical, manipulative, or exploitative design patterns will also be rejected."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Applications promoting gambling or games of chance involving real-world money are not permitted."

### POLICY-18: Distribute the project in a verifiable manner and follow the conventions of its ecosystem.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Projects must demonstrate reasonable structure, organization, maintainability, and be distributed in a verifiable manner."

### POLICY-19: Show a meaningful development history, real-world use and a commitment to maintenance.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions must demonstrate a meaningful history of development or existence, evidence of real-world use and a clear commitment to ongoing maintenance."

Source-available projects need a sustained commit history and tagged releases; a very young app is generally refused.

### POLICY-20: Expect a submitter's prior conduct to count: abandoned apps and policy violations can sink a submission.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submission decisions may take a submitter's prior conduct into account."

### POLICY-21: Disclose paid features upfront, price them reasonably and let reviewers test the full app.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Any monetisation requirements or benefits must be disclosed upfront unambiguously and should be clearly visible to the users."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Reviewers must be able to access and test the application's full functionality during the review process if necessary."

Applies where the app itself requires payment; donations are out of scope.

### POLICY-22: Do not alter monetisation in a way that substantially degrades the experience after acceptance.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "The prices, and the benefits provided to the users must not be altered in a way that would substantially degrade the user experience upon acceptance."

### POLICY-23: Do not submit anything misleading, malicious or illegal.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions that impersonate, engage or encourage to engage in unlawful activities; provide false, misleading information and functionality; attempt to deceive or violate any laws, trademarks and copyrights; act in a malicious manner or contains malicious code will not be accepted."

### POLICY-24: Disclose AI-generated code, documentation, packaging or other material, naming the parts and the extent.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submitters must disclose any AI-generated code, documentation, packaging, or other material they know or reasonably believe is included in the application or its Flathub packaging."


### POLICY-25: Keep AI-generated or AI-assisted content out of the Flathub manifest.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Flathub manifests must not contain AI-generated or AI-assisted content."

Disclosure does not exempt a manifest from this.

### POLICY-26: Do not let AI tools open or automate submission pull requests, write their text, or request AI-agent reviews.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "AI tools or agents must not open or automate Flathub submission pull requests, or generate their commit messages, descriptions, review comments, or replies."

### POLICY-27: Give an extension or BaseApp a clear use case and prospective users.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Flatpak extensions that add support for new languages, language specific tooling etc. or BaseApps will need a clear use case defined and prospective users to be accepted."

### POLICY-28: Build extensions and BaseApps against a runtime with a stable ABI and keep a stable ABI per branch.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "BaseApps and Extensions must be built against a runtime that provides a stable ABI and performs ABI checks as part of their releases."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "BaseApps and Extensions must themselves maintain a stable ABI in a given branch and must not depend or use any private ABI from the runtime"

## Licence and sources

### LIC-01: Allow legal redistribution and declare the licence correctly in the metainfo.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "All content hosted on Flathub must allow legal redistribution, and the license must be correctly specified in the app's MetaInfo file."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "License must be correctly declared in the metainfo file and must match with license information available in its source."

### LIC-02: Use the `extra-data` source type for non-redistributable sources.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Non-redistributable sources must use extra-data source type."

Upstream authors submitting their own app generally need no `extra-data`.

### LIC-03: Do not let the app name or icon violate trademarks, and keep them distinct.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Any part of the application such as the name or icon must not violate any trademarks and must be distinct."

### LIC-04: Do not use a restrictive licence for the manifest repository contents.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "restrictive licenses must not be used and the general recommendation is to use permissive licenses such as MIT, 0BSD, or the Unlicense for Flatpak manifests and any other build manifests."

No licence is required; without one the contributors keep their copyright.

### LIC-05: Install every module's licence files to `$FLATPAK_DEST/share/licenses/$FLATPAK_ID`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Application maintainers and submitters must ensure that license files for each module in the Flatpak manifest is installed to `$FLATPAK_DEST/share/licenses/$FLATPAK_ID`."

flatpak-builder does this for common file names in the source root; otherwise `install -Dm0644 LICENSE -t $FLATPAK_DEST/share/licenses/$FLATPAK_ID/<module>`.

### LIC-06: List every dependency as a source with a public URL, or as a local source in the pull request.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "All dependencies needed to build and run the application must be present in the manifest as sources with publicly accessible URLs or must be included as local sources in the submission pull request."

### LIC-07: Do not rely on network access during the build.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "There is no network access during the build process. This means using `--share=network` inside `build-args` will not work."

### LIC-08: Do not put binary or precompiled files, source code or build artifacts in the submission.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Binary or precompiled files must not be present in the submission pull request."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Under no circumstances should source code nor build artifacts be included in the submission."

### LIC-09: Build source-available apps and their bundled dependencies entirely from source.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "All source available submissions must be built entirely from source code."

Exceptions go to well-known vendors case by case; niche tooling is no ground.

### LIC-10: Include a complete English localisation of the UI, desktop file, metainfo and docs.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "All submissions must include a complete English localisation for their user interface, user-facing content, desktop file, metainfo and any readme or documentation."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Low quality, automated or machine-generated or mixed translations cannot be used."

Region-specific apps are exempt; an app available only in other locales says so in its metadata.

### LIC-11: Stay close to upstream and ship every patch with the manifest.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions must aim to distribute the application with minimal modifications and must closely follow the upstream source."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "all patches must be included in the submission along with the manifest."

### LIC-12: Publish only stable releases to Flathub; no nightlies or daily snapshots.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Nightly releases, development snapshots, or any software requiring daily updates must not be published to either repo."

### LIC-13: Submit a new app to the stable repository, not to beta.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "New application submissions will not be accepted directly into the Flathub beta repository."

### LIC-14: Put the manifest at the top level, named after the app ID with `.json`, `.yml` or `.yaml`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "The application manifest must be at the top level and named after the application ID with the extension `.json`, `.yml` or `.yaml` depending on whether it is a JSON or YAML file."

### LIC-15: Use runtimes hosted on Flathub, at their latest version at submission.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "The runtime(s) used in the manifest must be hosted on Flathub and must be the latest version at that time of submission."

### LIC-16: Add a `flathub.json` next to the manifest when the app supports only one architecture.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "If the application is supported on only one architecture, please include a `flathub.json` file in the submission pull request"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "The `flathub.json` file must reside in the top-level root, next to the Flatpak manifest."

### LIC-17: Create sub-manifests only when generated by external tooling.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Sub-manifests with sources must only be created when they are generated using an external tooling or in an automatic manner, otherwise, everything must be in the main manifest."

## Submission

### SUB-01: Read the generative AI policy before submitting.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Please see the Generative AI policy before submitting."

### SUB-02: Build and run the submission locally with `org.flatpak.Builder` first.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "It's best practice to make sure your submission correctly builds and runs locally with Flatpak."
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Flathub recommends using org.flatpak.Builder to build the application."

`flatpak run --command=flathub-build org.flatpak.Builder --install <manifest>`, then `flatpak run <app id>`.

### SUB-03: Build an `extra-data` app with `flathub-build` and install the result from `./repo`.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "flatpak run --command=flathub-build org.flatpak.Builder <manifest>"

Then `flatpak install --user -y ./repo $FLATPAK_ID`.

### SUB-04: Run the linter on the manifest and the repo once before opening the pull request.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Please try to run the linter once locally."

`flatpak run --command=flatpak-builder-lint org.flatpak.Builder manifest <manifest>`, then `... repo repo`.

### SUB-05: Explain in the pull request why the app needs its permissions.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Explain why the app needs its permissions in the pull request."

### SUB-06: Open the submission as a pull request against the `new-pr` base branch, not `master`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Please do not open the PR against the `master` base branch of flathub/flathub repository."
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Now open a pull request against the new-pr base branch on GitHub."

Fork `flathub/flathub` with "Copy the master branch only" unchecked, then `git checkout -b my-app-submission new-pr`.

### SUB-07: Title the pull request "Add org.example.MyAwesomeApp".

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "The title of the PR should be "Add org.example.MyAwesomeApp"."

### SUB-08: Keep the pull request template.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Pull requests that remove the template, does not follow the submission guidelines or contain excessive AI-generated content may be closed without a review."

### SUB-09: Answer every reviewer comment on the same pull request; never close it to address them.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Please note that at no point during the submission process is it necessary to close the pull request in order to address review comments"
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Reviewers may post comments, ask for certain changes, fixes or clarifications. Please answer all these questions."

Do not merge `master` into the submission branch either.

### SUB-10: Do not spam or waste reviewer time.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "In general, spammy activity, wasting reviewer's time may result in closing the pull request and/or a ban from further submissions."

### SUB-11: Start a test build on the pull request with `bot, build` once comments are resolved.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Once all comments are resolved, a test build can be started on the pull request by commenting `bot, build`."

### SUB-12: Expect a rejection at any stage, or a recall after merge, if the app is unsuitable.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "submissions can be rejected at any stage or recalled post-merge if it is determined to be not suitable for Flathub."

### SUB-13: Enable 2FA on GitHub and accept the repository invitation within one week of approval.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Please make sure to have 2FA enabled on GitHub and accept it within one week."

Approved submissions are merged into a new repository under the `flathub` organisation.

### SUB-14: Use the submission process only for new apps and renames, never for updates.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "This procedure is only for submitting new applications (or renaming). At no point an update ever needs to go through this process."

### SUB-15: Get a third-party submission's licence and terms of use to allow it.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "third party submissions are allowed as long as the application's license and terms of use (if any) do not block it."

An app distributed without its owner's consent: open an issue on `flathub/flathub`.

### SUB-16: Use a code-hosting service for the website if you have no domain of your own.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "If you don’t have your own domain or website, you can use a code hosting service such as GitHub, GitLab, or Codeberg etc."

### SUB-17: Expect test builds to show no screenshots.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Screenshots don't work from any test builds."

They appear after the merged submission's official build is published.

## Review

### REVIEW-01: Link the domain from the app ID to the submission, and make it allow verification.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Ensure the domain from the app ID is linked to the submission, manually check by going to the website. Check if the domain will allow verification on website."

### REVIEW-02: Be able to show you control the domain, or that it relates to upstream for a community repackage.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "we should verify that the submitter controls the domain or the website or in case of community repackages - that the domain is related to upstream and the website mentions the app or its authors etc."

### REVIEW-03: Make the app do what the submission claims; reviewers use the test builds to check.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Ensure the applications are functional and do/act what submitter claims by using the test builds."

### REVIEW-04: Expect permissions to be checked against the permission requirements, with a separate assessment.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Check permissions against the permission requirements and review permission assessments."

### REVIEW-05: Do not expect a linter exception to approve permissions.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Linter exceptions do not approve permissions."

### REVIEW-06: Fix remaining linter errors, or request an exception where appropriate.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Ask authors to fix remaining linter errors or request linter exceptions where appropriate."

### REVIEW-07: Expect a test build before the merge.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Do a test build before merge."

### REVIEW-08: Keep app name and icon in the metainfo and desktop file free of trademark violations.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Verify that no user-visible elements of the submission - such as the app name or icon in the metainfo or desktop file, violate trademarks."

### REVIEW-09: Use `org.gnome.` only for apps on the GNOME registered-app-ids list.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "`org.gnome` ID is moderated"
- Source: https://docs.flathub.org/docs/for-team-members/review, "provides the current applications that are allowed to use it."

### REVIEW-10: Use `org.kde.` only for projects in a KDE group; the `flathub/kde` team is cc-ed.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Apps belonging to a group here are allowed to use `org.kde` IDs. flathub/kde team should be cc-ed for `org.kde.` submissions."

### REVIEW-11: Reject a permission request only with a rationale; expect the bot to post it on the pull request.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Reject requires a rationale explaining why the access is not acceptable."
- Source: https://docs.flathub.org/docs/for-team-members/review, "The bot posts decision rationale on the pull request, except when snoozing."

### REVIEW-12: Expect a held build to be reviewed separately from a permission decision.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-team-members/review, "Permission decisions do not approve unrelated moderation requests or automatically release an existing publication hold. Review held builds separately."

## Verification

### VERIFY-01: Verify the app through the domain of its app ID.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "Verification is done by verifying the developer's identity through their ownership of the domain associated with the app ID."
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "The methods available for verification depend on the app ID."

### VERIFY-02: Get collaborator access to the app repository, then verify in the Developer Portal.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "you will need collaborator access to the application repository."

Log in to Flathub, open the Developer Portal, pick the app, then "Verification".

### VERIFY-03: Place the app's token at `https://<domain>/.well-known/org.flathub.VerifiedApps.txt`.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "would require verifying ownership of the `example.com` domain by placing the uniquely generated token at `https://example.com/.well-known/org.flathub.VerifiedApps.txt`."

One token per line for several apps; lines starting with `#` are ignored.

### VERIFY-04: Serve the verification file over HTTPS.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "verification of the well-known URI will follow redirects but HTTPS is mandatory."

### VERIFY-05: Verify by DNS with a TXT record at `_flathub.<domain>`; keep existing TXT records.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "Flathub looks up a TXT record at `_flathub.{domain}`"
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "Do not remove any existing TXT records."

### VERIFY-06: Verify an `io.github.`, `io.gitlab.`, `org.gnome.` or `org.kde.` app by logging in with an authorised account.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "may be verified by authenticating with Flathub using an authorized account."

GitHub: the account owns the repository, or is admin of the organisation. GitLab: owner, or owner, maintainer or developer of the group.

### VERIFY-07: Do not use a `com.github.` or `com.gitlab.` ID for a new app.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "no new apps with these prefixes will be accepted"

### VERIFY-08: Resubmit with the correct ID when the ID prevents verification.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "In most cases, the application needs to be resubmitted with the correct application ID."

### VERIFY-09: Do not expect extensions or runtimes to be verifiable.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/verification, "Verification is only for applications. Extensions or runtimes are not supported."

## Maintenance

### MAINT-01: Comply with the Flathub policies in effect when the submission was accepted.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Adhere to and comply with the Flathub policies"

### MAINT-02: Update through a pull request to the app repository, and merge it only after a successful, tested build.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Test the builds produced in pull requests before merging the pull request."
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Updating an application on Flathub (unless it is a direct-upload) is done by submitting a pull request to the application repository on GitHub."

### MAINT-03: Use only the `master` and `beta` git branches, with the `stable` and `beta` ref branches.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Applications must only use either `master` or `beta` git branches and the corresponding `stable` and `beta` Flatpak ref branches respectively. No other git or ref branches are allowed for applications."

`branch/*` is reserved for BaseApps and Extensions.

### MAINT-04: Add `x-checker-data` to sources so the External Data Checker proposes updates.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "If the manifest has `x-checker-data` defined for sources and they have an update, the action will submit a PR with the update"

It runs every two hours, on the default branch only.

### MAINT-05: Avoid automatically merging updates.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "It is highly recommended to avoid automatically merging updates to ensure each build that is going to be published is tested by the maintainer."

### MAINT-06: Enable `automerge-flathubbot-prs` only with a linter exception, for a verified app or a rotating extra-data source.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "`automerge-flathubbot-prs` requires a linter exception for `flathub-json-automerge-enabled`."
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "is only granted if the volume of updates is not execissive and/or the application in question is verified."

`flathub.json`: `{"automerge-flathubbot-prs": true}`.

### MAINT-07: Keep custom update workflows to reasonable intervals and opt out of the global checker.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Please ensure that custom workflows are restricted to reasonable intervals for example once a week and not hourly or daily."
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "If using a custom workflow, please ensure to opt-out of the global External data checker action."

`flathub.json`: `{"disable-external-data-checker": true}`.

### MAINT-08: Limit architectures with `only-arches` or `skip-arches` in `flathub.json`.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "If your application does not work on some architectures, you can configure it to skip or build certain architectures."

`{"only-arches": ["x86_64"]}` or `{"skip-arches": ["aarch64"]}`; builders exist for `x86_64` and `aarch64`.

### MAINT-09: Ask for removal of an architecture that already had a published version.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Dropping the build for an architecture that already had a version published, will cause it to remain stuck on that version indefinitely."

### MAINT-10: Keep the runtime up to date and avoid end-of-life runtimes.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Keep the runtime up to date where feasible, and avoid relying on end-of-life (EOL) runtimes"

### MAINT-11: Publish a beta version only after the app is in stable; open a pull request into the default branch before creating `beta`.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Please make a pull request first targeting the current default git branch before creating or pushing the `beta` git branch."

Create `beta` from `master`, merge the PR branch, push; later changes go through pull requests.

### MAINT-12: Migrate a beta build to stable after a reasonable period.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Beta builds are not intended to be permanent and should be migrated to the stable repository after a reasonable period"

### MAINT-13: Mark the app end-of-life with `end-of-life` in `flathub.json` when development stops.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Mark the application as end-of-life (EOL) if development has ceased or the application is no longer functional."

`{"end-of-life": "This application is no longer maintained."}`; repeat on `beta` if it exists.

### MAINT-14: Rename an app ID by resubmitting under the new ID.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "If at any point, the ID needs to be renamed, the application first needs to be resubmitted with the new ID."

### MAINT-15: List the old ID in `provides` and `replaces` of the new metainfo.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "The old ID must be added to the `provides` and `replaces` tags of the new Metainfo file."

### MAINT-16: EOL-rebase the old app to the new ID with `end-of-life-rebase` once the new one is published.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "the old application should be EOL rebased to the new ID so that users can transition smoothly."

`{"end-of-life": "...renamed to the.new.appid.", "end-of-life-rebase": "the.new.appid"}`; same remote and branch only.

### MAINT-17: Do not rename an ID without changing the domain, or right after acceptance.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "A rename that does not change the domain portion of the Flatpak ID."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "A rename requested immediately after the initial submission has been accepted."

Both are listed as rename requests that will not be accepted.

### MAINT-18: Treat a linter exception as temporary and give it an explanatory reason.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Exceptions should always be treated as a temporary measure rather than a permanent solution."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Please make sure the reason is explanatory."

Requested by pull request to `flathub/flatpak-builder-lint`, in `exceptions.json`, one entry per app.

### MAINT-19: Do not use an LLM to handle a linter exception pull request.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Please do not use LLMs in any way to handle exceptions PRs. The exception can be permanently denied in that case."

### MAINT-20: Do not request an exception for a bug in the app.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Exceptions will not be granted if the request is due to a bug in the application."

### MAINT-21: Explain a permission change in the pull request description.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "When a pull request changes permissions, explain why the application needs the exact access in the pull request."

A GitHub approval does not approve permissions.

### MAINT-22: Test a build locally with `org.flatpak.Builder` to reproduce Flathub's environment.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "To reproduce the build tooling and environment used by Flathub for test and official builds, use the `org.flatpak.Builder` package to build the app."

### MAINT-23: Uninstall the test build (ref ending in `/test`) after testing.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Once testing is done, it should be uninstalled via `flatpak remove`"

### MAINT-24: Reply to an issue opened for a rejected held build.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "The maintainer of the app is supposed to reply to that and answer any queries or fix the issues mentioned."

Builds are held for moderation when permissions or critical AppStream fields change.

### MAINT-25: Ask for an external runner when the app exhausts the CI limits.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Apps that exhaust any of these limits will fail to build and needs to be sparingly redirected to external runners."

### MAINT-26: Opt out of LLM build diagnosis with `disable-llm-diagnosis` if build logs must not be sent to a model.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "The build logs are then not sent to the language model."

`flathub.json`: `{"disable-llm-diagnosis": true}`.

### MAINT-27: In the Flathub repository, run only `flathub` organisation actions and `peter-evans/create-pull-request`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/github-actions, "If your application is hosted in the Flathub GitHub organization, you can use these actions, all others are not allowed:"

### MAINT-28: Run custom actions that push or comment on pull requests rarely, since each push creates a build.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/github-actions, "Since every such push creates a new build, too many triggers can overload the Flathub build infrastructure."

### MAINT-29: Keep the Flathub repository small: no source code or binaries.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Flathub is not intended to host neither application source code nor binaries, including that of any dependencies."

## Outside Flathub

### REPO-01: Publish through a hosted repository where updates matter; it is the preferred way.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/single-file-bundles.html, "Hosting a repository is the preferred way to distribute an application, since repositories allow applications to be updated."

### REPO-02: Enable HTTP keep-alive on the server hosting the repository.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/hosting-a-repository.html, "it is important to enable HTTP keep-alive on the web server that is hosting your repository."

### REPO-03: Generate static deltas for faster downloads.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/hosting-a-repository.html, "``flatpak build-update-repo --generate-static-deltas`` option."

### REPO-04: Offer a `.flatpakrepo` file so users can add the repository.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/hosting-a-repository.html, "``.flatpakrepo`` files are a convenient way to let users add a repository."

### REPO-05: Put the base64 GPG key that signs the repository in `.flatpakrepo` and `.flatpakref` files.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/hosting-a-repository.html, "``.flatpakrepo`` files should include the base64-encoded version of the GPG key that was used to sign the repository."
- Source: https://docs.flatpak.org/en/latest/repositories.html, "``.flatpakref`` files should include the base64-encoded version of the GPG key that was used to sign the repository."

`base64 --wrap=0 < key.gpg`.

### REPO-06: Offer a `.flatpakref` file for one-click installs; it adds the repository and runtime repo on demand.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/repositories.html, "``.flatpakref`` files can be used in combination with repositories to provide an additional, easy way for users to install an application"

### REPO-07: Use a single-file bundle only for direct downloads, removable media or email; prefer `flatpak create-usb` offline.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/single-file-bundles.html, "the preferred way of distributing applications offline is with the create-usb command"

`flatpak build-bundle repo app.flatpak <id> --runtime-repo=<flatpakrepo URL>`; bundles carry no dependencies or AppStream data.
