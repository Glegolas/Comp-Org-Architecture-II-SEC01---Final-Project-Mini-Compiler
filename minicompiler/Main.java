/* PROJECT: MINI-COMPILER 
 * START DATE: 11/16/2026
 *
 *
 * GOAL: Convert .txt high-level language into assembly using Java.
 *
 *
 * STEPS: 
 *	1. Get input file from user [-done: idea A, "java Main file.txt"-] 
 *
 *    	(easy: idea A): Get file-path from the terminal by calling the program directly with a command like "java Main [insert file path here]" 
 *                - PROS: Immediately passes a String array to the 'public static void main' method in ordered fragments, 
 *                - CONS: Relies on the terminal for input, retrieving exact filepaths can get tedious depending on there location
 *
 *      (medium: idea B): Get file-path from a ui-interface using a java ui library like swing.
 *                - PROS: Extremely easy to navigate for file selection.
 *                - CONS: Using an external library could introduce unknown errors/interactions,
 *                        the library could be unsupported or broken on certain operating systems.
 *
 *      (comment) Liam: I'd say implementing idea A first then if enough time is avaliable, we could make idea B an optional feature through a command argument.                        
 *
 *  2. Read file and translate it into machine-code that will be representated as a giant string. [-done: tokens -> assembly in a StringBuilder-] 
 *     
 *      (comment) Liam: Making a giant string could also NOT be the move here, but I'm just putting it here for now.
 *      (comment) Jared: Identify each type of text by splitting where the spaces are, giving them all a different meaning based on if it is a keyword, identifier, or delimiter. Save their location in the file by line/column
 *      (comment) Liam: We could make each token type a seperate class (KeywordToken, IdentifierToken, and DelimiterToken) and store them in a parent class (TokenizedFileContent) to organize.
 *                      Just trying to think of how each token is going to interact with one another and how location is going to be tracked between them.
 *      
 *
 *  3. Turn the string into a .s output file. 
 * 
 *      - Done for expressions, integer vars, and single-tier if / else if / else.
 *
 *  4. Run the file. [-by hand: gcc out.s, ./a.out, echo $?-]
 *
 */

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Scanner;


public class Main {

	/** MEMBERS *********************************************************/

	// MEMORY ALLOCATION
	private static int nextOffset = 0;

	// Unique label numbers for jumps (.L1, .L2, ...)
	private static int labelCounter = 1;

	// Last variable that got assigned; its value becomes the exit code
	private static Identifier lastId = null;

	// FILE-RELATED CONSTANTS
	private static final String ACCEPTED_FILE_EXTENSION = ".txt";
	
	// ERROR MESSAGES
	private static final String ERRORMSG_NO_ARGUMENTS = "No input file path was given.";
	private static final String ERRORMSG_INVALID_PATH = "The input file's path is invalid.";
	private static final String ERRORMSG_INVALID_FILETYPE = "The input file is not a valid file type.";
	private static final String ERRORMSG_INPUT_FILE_IS_UNREADABLE = "The input file is unreadable.";
	private static final String ERRORMSG_FAILED_TO_TOKENIZE_FILE = "The input file cannot be tokenized.";

	// PATTERNS
	private static final String DELIMITING_REGEX = "\\s+";
	// Operators/punctuation that get spaces put around them so "a=b+5;" still splits cleanly
	// (longer operators like == go first so they aren't split into two '=')
	private static final String PAD_REGEX        = "(==|!=|<=|>=|[<>=+*/;{}])";
	// A '-' right after a name/number is subtraction; otherwise it stays attached (negative literal like -5)
	private static final String MINUS_REGEX      = "([A-Za-z0-9_])\\s*-";
	private static final String VARIABLE_REGEX   = "([a-zA-Z_])[a-zA-z0-9_]*";
	private static final String INTEGER_REGEX    = "0|([-]?[1-9][0-9]*)";

	/** ENUMS ***********************************************************/

	private enum DataType {
		INT,
		//FLOAT,
		//BOOL
	}

	private enum KeywordType {
		INIT_INT,
		//INIT_FLOAT,
		//INIT_BOOL,
		RETURN,
		//BREAK,
		IF,
		ELSE
	}

	private enum OperatorType {
		EQ,      // ==
		NEQ,     // !=
		GREATER, // >
		LESSER,  // <
		GRTEQ,   // >=
		LESEQ,   // <=
		NOT,     // ! (implementation will require this to be a seperate token so it needs to be in the delimiter pattern)
		INIT,    // =
		ADD,     // +
		SUB,     // -
		MUL,     // *
		DIV      // /
	}

	private enum PunctuationType {
		END,         // ;
		END_SCOPE,   // }
		START_SCOPE, // {
	}

	private enum ExpressionType {
		BOOL,
		INT,
		//FLOAT
	}

	/** CLASSES ********************************************************/

	// ABSTRACTS
	private static abstract class Token {
		public int lineNumber;
		public int linePos;
		public String fragment; 
		public Token(String fragment, int lineNumber, int linePos) { this.fragment = fragment; this.lineNumber = lineNumber; this.linePos = linePos; }
	}

	private static abstract class Literal extends Token {
		public Literal(String fragment, int lineNumber, int linePos) { super(fragment, lineNumber, linePos); }
	}

	// TOKENS
	private static class Keyword extends Token {
		public KeywordType keywordType;
		public Keyword(String fragment, int lineNumber, int linePos, KeywordType keywordType) { super(fragment, lineNumber, linePos); this.keywordType = keywordType; }
	}

	private static class Operator extends Token {
		public OperatorType opType;
        public Operator(String fragment, int lineNumber, int linePos, OperatorType opType) { super(fragment, lineNumber, linePos); this.opType = opType; }
	}

	private static class Identifier extends Token {
		public int offset;   
		public Keyword initializer;
		public Literal value;
		public int refCount = 0;
		public Identifier(String fragment, int lineNumber, int linePos) { super(fragment, lineNumber, linePos); }
	}

	// LITERALS
	private static class BoolLiteral extends Literal {
		public boolean value;
		public BoolLiteral(String fragment, int lineNumber, int linePos, boolean value) { super(fragment, lineNumber, linePos); this.value = value; }
	}

	private static class IntLiteral extends Literal {
		public int value;
		public IntLiteral(String fragment, int lineNumber, int linePos, int value) { super(fragment, lineNumber, linePos); this.value = value; }
	}

	/*******************************************************************/

	/** DEBUGGING ******************************************************/

	private static void printTokens(ArrayList<ArrayList<Token>> tokens) {
		for (int lineNumber = 0; lineNumber<tokens.size(); ++lineNumber) {
			ArrayList<Token> line = tokens.get(lineNumber);
			System.out.print("LINE " + lineNumber + ":   ");
			for (int linePos = 0; linePos<line.size(); ++linePos) {
				System.out.print(line.get(linePos).getClass().getName() + " ");
			}
			System.out.println();
		}
	}

	/*******************************************************************/
	
	/** METHODS ********************************************************/

	//Allocating memory space for data types
	private static void allocate(Identifier id) {
		nextOffset += 4;
		id.offset = nextOffset;       
	}


	private static String valueOf(Token t) {
    	if (t instanceof IntLiteral) {
        	return t.fragment;
    	}

    	Identifier id = (Identifier) t;
    	return "DWORD PTR [rbp-" + id.offset + "]";
	}

	private static void emitExpression(ArrayList<Token> expr, StringBuilder asm) {

    // eax is a running total
    asm.append("    mov eax, 0\n");

	// Dynamic string that can be either add or sub depending on the operation
    String pendingOp = "add";   

    int i = 0;
    while (i < expr.size()) {
        // Start a new term with its first value
		// ecx is the term currently being operated on
        asm.append("    mov ecx, ").append(valueOf(expr.get(i))).append("\n");
        i++;

        // While the next operator is *, multiply into ecx
        while (i < expr.size()) {
            Token t = expr.get(i);
            if (!(t instanceof Operator)) {
                sendUniqueTokenErrorMessage(t);
            }
            Operator op = (Operator) t;

            if (op.opType != OperatorType.MUL) {
                break;   // it's + or -, so this term is finished
            }

			// Get value to the right side of multiplication
            asm.append("    mov edx, ").append(valueOf(expr.get(i + 1))).append("\n");
			// Multiply them
            asm.append("    imul ecx, edx\n");
            i += 2;
        }

        // Once there is no more immediate multiplication, add the value to the running total (eax)
        asm.append("    ").append(pendingOp).append(" eax, ecx\n");

        // Read the + or - that comes next
        if (i < expr.size()) {
            Operator op = (Operator) expr.get(i);
            if (op.opType == OperatorType.ADD) {
                pendingOp = "add";
            } else if (op.opType == OperatorType.SUB) {
                pendingOp = "sub";
            } else {
                sendUniqueTokenErrorMessage(op);
            }
            i++;
        }
    }
}

	private static void emitDeclaration(Identifier id, ArrayList<Token> expr, StringBuilder asm) {
		// Variable assigned without "int" (like a = 5;) still needs a [rbp-X] slot
		if (id.offset == 0) { allocate(id); }
		lastId = id;
		emitExpression(expr, asm);
		//Assigns value to the new eax after performing required operations
		asm.append("    mov DWORD PTR [rbp-").append(id.offset).append("], eax\n");
	}

	// Emits one simple statement: "int a = 5;", "int a;" or "a = a + 1;" (the trailing ; is optional)
	private static void emitStatement(ArrayList<Token> line, StringBuilder asm) {
		Token first = line.get(0);
		int end = line.size();

		if (first instanceof Keyword) {
			Identifier id = (Identifier) line.get(1);
			allocate(id);

			// Only emit code if there's an "= expression" part
			if (end > 3) {
				//Creates a sub array with everything after equals sign
				ArrayList<Token> expr = new ArrayList<>(line.subList(3, end));
				emitDeclaration(id, expr, asm);
			}
		}
		// If the line doesnt start with a keyword but does start with an identifier, it's an assignment
		else if (first instanceof Identifier id) {
			ArrayList<Token> expr = new ArrayList<>(line.subList(2, end));
			emitDeclaration(id, expr, asm);
		}
	}

	// Emits: mov eax, left / cmp eax, right / jump to skipLabel when the condition is FALSE.
	// The jump is the opposite of the comparison (a > b falls through into the body, so we jump with jle).
	private static void emitCondition(Token left, Token op, Token right, String skipLabel, StringBuilder asm) {
		asm.append("    mov eax, ").append(valueOf(left)).append("\n");
		asm.append("    cmp eax, ").append(valueOf(right)).append("\n");

		String jump = "";
		if (op instanceof Operator o) {
			switch (o.opType) {
				case EQ      -> jump = "jne";
				case NEQ     -> jump = "je";
				case GREATER -> jump = "jle";
				case LESSER  -> jump = "jge";
				case GRTEQ   -> jump = "jl";
				case LESEQ   -> jump = "jg";
				default -> sendUniqueTokenErrorMessage(op);
			}
		} else {
			sendUniqueTokenErrorMessage(op);
		}
		asm.append("    ").append(jump).append(" ").append(skipLabel).append("\n");
	}

	// Handles an if / else if / else chain starting at line 'start'. Each branch is a header line
	// followed by ONE statement line. Returns the index of the last line used.
	private static int emitIfChain(ArrayList<ArrayList<Token>> tokens, int start, StringBuilder asm) {
		String endLabel = ".L" + labelCounter++; // every finished branch jumps here
		int i = start;
		boolean more = true;

		while (more) {
			ArrayList<Token> header = tokens.get(i);
			if (i + 1 >= tokens.size()) { sendUniqueTokenErrorMessage(header.get(0)); } // no body line

			// "if <cond>" and "else if <cond>" have a condition, plain "else" does not
			int condStart = 1;
			boolean hasCond = true;
			if (((Keyword) header.get(0)).keywordType == KeywordType.ELSE) {
				if (header.size() > 1 && header.get(1) instanceof Keyword k && k.keywordType == KeywordType.IF) {
					condStart = 2;
				} else {
					hasCond = false;
				}
			}

			// If the condition is false, jump past this branch to the next one
			String nextLabel = ".L" + labelCounter++;
			if (hasCond) {
				emitCondition(header.get(condStart), header.get(condStart + 1), header.get(condStart + 2), nextLabel, asm);
			}

			// The branch's single statement
			emitStatement(tokens.get(i + 1), asm);
			i += 2;

			// Is the next line an else / else if that belongs to this chain?
			more = hasCond && i < tokens.size()
				&& tokens.get(i).get(0) instanceof Keyword k && k.keywordType == KeywordType.ELSE;

			// Finished this branch, so skip over the remaining branches
			if (more) { asm.append("    jmp ").append(endLabel).append("\n"); }
			if (hasCond) { asm.append(nextLabel).append(":\n"); }
		}

		asm.append(endLabel).append(":\n");
		return i - 1;
	}

	private static void iterateLines(ArrayList<ArrayList<Token>> tokens, StringBuilder asm){

		for (int i = 0; i < tokens.size(); i++) {
			ArrayList<Token> line = tokens.get(i);
			Token first = line.get(0);

			// "if" lines go to the control-flow helper, which also consumes the else lines
			if (first instanceof Keyword k && k.keywordType == KeywordType.IF) {
				i = emitIfChain(tokens, i, asm);
			} else {
				emitStatement(line, asm);
			}
		}
	}
	
	//Writes the finalized assembly to the file path
	private static void writeAssembly(StringBuilder body, String path) throws IOException {
		String frame = String.valueOf(((nextOffset + 15) / 16) * 16);

		// Return the last assigned variable (eax holds the return value / exit code)
		String result = (lastId == null) ? "0" : valueOf(lastId);
		String out =
			".intel_syntax noprefix\n" +
			".globl main\n" +
			"main:\n" +
			"    push rbp\n" +
			"    mov rbp, rsp\n" +
			"    sub rsp, " + frame + "\n" +   //frame is how much memory is allocated
			body +
			"    mov eax, " + result + "\n" +
			"    leave\n" +
			"    ret\n";

		Files.writeString(Path.of(path), out);
	}

	// LEXICAL ANALYSIS: Reads through a file, splits each line into fragments, and generates tokens based off them. Returns all tokens in an 2d arraylist with each row representing
	// the tokens in each line.
	private static ArrayList<ArrayList<Token>> lexicalAnalysis(File file) {

		HashMap<String, Identifier> idCache = new HashMap<String, Identifier>();
		ArrayList<ArrayList<Token>> lines = new ArrayList<ArrayList<Token>>();

		try (Scanner reader = new Scanner(file)) {
			for (int lineNumber = 0; reader.hasNextLine(); ++lineNumber) {

				// Clean the line: swap en-dashes (\u2013) for '-', trim indentation, and skip blank lines
				String text = reader.nextLine().replace('\u2013', '-').trim();
				if (text.isEmpty()) { continue; }

				// Put spaces around operators/semicolons (so "a=b+5;" works), then split on whitespace
				text = text.replaceAll(PAD_REGEX, " $1 ");
				text = text.replaceAll(MINUS_REGEX, "$1 - ");
				String[] fragments = text.trim().split(DELIMITING_REGEX);

				ArrayList<Token> line = new ArrayList<Token>();
				lines.add(line);

				// Iterate through each fragment of the line.
				for (int linePos = 0; linePos<fragments.length; ++linePos) {

					String fragment = fragments[linePos];
					// System.out.println("FRAGMENT AT " + linePos + ": " + fragment);

					Token token = null;
					switch(fragment) {
						case "+" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.ADD);
						case "-" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.SUB);
						case "*" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.MUL);
						case "/" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.DIV);
						case "!=" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.NEQ);
						case ">" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.GREATER);
						case "<" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.LESSER);
						case ">=" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.GRTEQ);
						case "<=" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.LESEQ);
						case "=" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.INIT);
						case "==" -> token = new Operator(fragment, lineNumber, linePos, OperatorType.EQ);
						case ";"  -> {break;}
						case "int" -> token = new Keyword(fragment, lineNumber, linePos, KeywordType.INIT_INT);
						case "if" -> token = new Keyword(fragment, lineNumber, linePos, KeywordType.IF);
						case "else" -> token = new Keyword(fragment, lineNumber, linePos, KeywordType.ELSE);
						//case "false" -> token = new BoolLiteral(fragment, lineNumber, linePos, false);
						//case "true" -> token = new BoolLiteral(fragment, lineNumber, linePos, true);
						default -> {
							if (fragment.matches(VARIABLE_REGEX)) {
								Identifier id = idCache.get(fragment);
								if (id != null) {
									token = id;	
								} else {
									id = new Identifier(fragment, lineNumber, linePos);
									token = id;
									idCache.put(fragment, id);
								}
							} else if (fragment.matches(INTEGER_REGEX)) {
								token = new IntLiteral(fragment, lineNumber, linePos, Integer.parseInt(fragment));
							} else {
								sendErrorMessage("Error tokenizing at line " + lineNumber + " at position " + linePos + ".\nThe word '" + fragment + "' is not tokenizable.");
							}
						}
					}

					if (token != null) {
						line.add(token);
					}
				}

			}

		} catch (FileNotFoundException e) { 
			sendErrorMessage(ERRORMSG_FAILED_TO_TOKENIZE_FILE);
		}

		return lines;

	}

	// Sends a passed error message and immediately exits the JVM.
	private static void sendErrorMessage(String msg) { System.err.println(msg); System.exit(-1); }

	// Sends an error message using a token as the context.
	private static void sendUniqueTokenErrorMessage(Token token) { sendErrorMessage("FAILED TO TOKENIZE FILE: Line " + token.lineNumber + " at token " + token.linePos + " : '" + token.fragment + "'"); }
	
	// Accepts a list of strings representing command-line arguments.
	// The primary argument (first argument) would be the file-path to the 
	// input file.
	private static File getValidFileFromInputArguments(String[] args) {
		
		// ERROR CHECK: No arguments passed.
		if (args.length == 0) { sendErrorMessage(ERRORMSG_NO_ARGUMENTS); }
		
		// Make a file object from the assumed path.
		// File objects do not check if they are valid, so manual validity
		// checks are needed.
		File file = new File(args[0]);
		
		// ERROR CHECK: Does the file not exist?
		if (!file.isFile()) { sendErrorMessage(ERRORMSG_INVALID_PATH); }
		
		// ERROR CHECK: Is the file not readable?
		if (!file.canRead()) { sendErrorMessage(ERRORMSG_INPUT_FILE_IS_UNREADABLE); }
		
		// ERROR CHECK: Does the file have a readable filetype?
		String filename = file.getName();
		if (filename.length() < 3 || !filename.endsWith(ACCEPTED_FILE_EXTENSION)) { sendErrorMessage(ERRORMSG_INVALID_FILETYPE); }
		
		return file;
	}
	
	public static void main(String[] args) {

		// TRANSLATE
		ArrayList<ArrayList<Token>> tokens = lexicalAnalysis(getValidFileFromInputArguments(args));
		StringBuilder asm = new StringBuilder();
		iterateLines(tokens, asm);
		
		// OUTPUT
		try {
        	writeAssembly(asm, "out.s");
    	} catch (IOException e) {
        	sendErrorMessage("Could not write the output file.");
    	}
	}
	
	/*******************************************************************/
}
